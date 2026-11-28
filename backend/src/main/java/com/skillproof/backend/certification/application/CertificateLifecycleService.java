package com.skillproof.backend.certification.application;

import com.skillproof.backend.certification.infrastructure.CertificationJdbcRepository;
import com.skillproof.backend.certification.infrastructure.LearnerWalletRepository;
import com.skillproof.backend.common.domain.BusinessException;
import com.skillproof.backend.identity.domain.AuthenticatedActor;
import com.skillproof.backend.organization.application.PermissionService;
import com.skillproof.backend.organization.domain.CoursePermission;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.web3j.crypto.Hash;
import org.web3j.utils.Numeric;

@Service
public class CertificateLifecycleService {
  private final CertificationJdbcRepository repo;private final LearnerWalletRepository learnerWallets;private final PermissionService permissions;private final String chainId,contract;
  public CertificateLifecycleService(CertificationJdbcRepository repo,LearnerWalletRepository learnerWallets,PermissionService permissions,@Value("${skillproof.blockchain.chain-id:31337}")String chainId,@Value("${skillproof.blockchain.contract-address:}")String contract){this.repo=repo;this.learnerWallets=learnerWallets;this.permissions=permissions;this.chainId=normalize(chainId);this.contract=contract;}
  @Transactional public Map<String,Object> issueForEligibleEnrollment(AuthenticatedActor actor,UUID program,UUID enrollment,String metadataUri){
    Map<String,Object> c;try{c=repo.eligibilityContext(enrollment,program);}catch(org.springframework.dao.EmptyResultDataAccessException e){throw BusinessException.notFound("CERTIFICATE_CONTEXT_NOT_FOUND","Certification program or enrollment does not exist");}
    UUID version=(UUID)c.get("course_version_id");
    UUID courseId=repo.programCourse(program);
    permissions.requireCoursePermission(actor,courseId,com.skillproof.backend.organization.domain.CoursePermission.ISSUE_CERTIFICATES);
    if(!Objects.equals(version,c.get("enrollment_version"))||!"APPROVED".equals(c.get("program_status"))||!"COMPLETED".equals(c.get("enrollment_status"))||!"ELIGIBLE".equals(c.get("eligibility_status")))throw BusinessException.conflict("CERTIFICATE_NOT_ELIGIBLE","The system has not marked this enrollment eligible for certification");
    if(c.get("assessment_attempt_id")!=null&&(!"PASSED".equals(c.get("attempt_status"))||!Objects.equals(enrollment,c.get("attempt_enrollment"))||!Objects.equals(version,c.get("attempt_course_version"))))throw BusinessException.conflict("CERTIFICATE_ASSESSMENT_NOT_PASSED","The final assessment attempt linked to eligibility is not passed");
    Object deadline=c.get("certification_deadline_at"),completed=c.get("completed_at");if(deadline!=null&&completed!=null&&asInstant(completed).isAfter(asInstant(deadline)))throw BusinessException.conflict("CERTIFICATION_DEADLINE_PASSED","The learner completed course requirements after the certification deadline");
    if(metadataUri==null||metadataUri.isBlank()||metadataUri.length()>1000||!(metadataUri.startsWith("ipfs://")||metadataUri.startsWith("https://")))throw BusinessException.badRequest("INVALID_CERTIFICATE_METADATA_URI","Use a public HTTPS or IPFS metadata URI");
    UUID cert=repo.existingCert(program,enrollment);
    if(cert!=null){Map<String,Object> existing=repo.certificateRecord(cert);if(!metadataUri.equals(existing.get("metadata_uri")))throw BusinessException.conflict("CERTIFICATE_METADATA_IMMUTABLE","A queued certificate cannot change its metadata URI");if(repo.hasConfirmedProvenance(cert))return issueResult(cert,repo.latestIssueOperation(cert).get("id"),"ISSUED");if(repo.hasActiveIssue(cert))return issueResult(cert,repo.latestIssueOperation(cert).get("id"),"PENDING");}
    UUID learner=(UUID)c.get("learner_id");
    if(repo.certificateFeeRequired(learner,version)&&!repo.certificateFeePaid(learner,version))throw BusinessException.conflict("CERTIFICATE_FEE_REQUIRED","The learner must pay the separately configured certificate fee before issuance");
    Map<String,Object> learnerWallet;try{learnerWallet=learnerWallets.verified(learner,chainId);}catch(org.springframework.dao.EmptyResultDataAccessException e){throw BusinessException.conflict("LEARNER_WALLET_REQUIRED","The learner must verify a wallet on the certificate chain first");}
    Map<String,Object> course=repo.courseForVersion(version);Object organization=course.get("organization_id");if(organization==null)throw BusinessException.conflict("ORGANIZATION_CERTIFICATE_REQUIRED","Independent courses cannot issue organization certificates");
    UUID issuer,issuerWallet;try{issuer=repo.approvedIssuer((UUID)organization);issuerWallet=repo.walletForApp(issuer,chainId);}catch(org.springframework.dao.EmptyResultDataAccessException e){throw BusinessException.conflict("ISSUER_WALLET_NOT_READY","Approved issuer wallet is not configured for this chain");}
    if(contract.isBlank())throw BusinessException.conflict("CERTIFICATE_CONTRACT_NOT_CONFIGURED","ERC-721 contract address is not configured");
    if(cert==null){String credential="skillproof:"+UUID.randomUUID();String hash=sha(program+":"+enrollment+":"+learner+":"+metadataUri);UUID attempt=c.get("assessment_attempt_id")==null?null:(UUID)c.get("assessment_attempt_id");cert=repo.createCertificate(program,learner,enrollment,attempt,credential,hash,metadataUri);}
    Map<String,Object> certRow=repo.certificateRecord(cert);String credential=String.valueOf(certRow.get("credential_id"));String key=Hash.sha3String(credential);String tokenId=new BigInteger(Numeric.cleanHexPrefix(key),16).toString(10);
    UUID operation=repo.queueIssue(cert,issuerWallet,actor.userId(),chainId,contract,tokenId);return issueResult(cert,operation,"PENDING");
  }
  public List<Map<String,Object>> eligibleEnrollments(AuthenticatedActor actor,UUID program){
    permissions.requireCoursePermission(actor,repo.programCourse(program),com.skillproof.backend.organization.domain.CoursePermission.ISSUE_CERTIFICATES);
    return repo.eligibleEnrollments(program);
  }
  @Transactional public UUID revoke(AuthenticatedActor actor,UUID certificateId,Map<String,Object> body){Map<String,Object> cert=repo.certificateForRevoke(certificateId);permissions.requireCoursePermission(actor,(UUID)repo.programCourseForCertificate(certificateId),CoursePermission.ISSUE_CERTIFICATES);if(!"ISSUED".equals(cert.get("status"))||!repo.hasConfirmedProvenance(certificateId))throw BusinessException.conflict("CERTIFICATE_NOT_ISSUED","Only an on-chain certificate may be revoked");UUID app=repo.approvedIssuer((UUID)cert.get("organization_id")),wallet=repo.walletForApp(app,chainId);return repo.queueRevoke(certificateId,wallet,actor.userId(),chainId,contract,required(body,"reason",200));}
  public List<Map<String,Object>> myCertificates(AuthenticatedActor actor){return repo.certificates(actor.userId());}
  private Map<String,Object> issueResult(UUID certificate,Object operation,String status){Map<String,Object> result=new java.util.LinkedHashMap<>();result.put("certificateId",certificate);result.put("status",status);if(operation!=null)result.put("chainOperationId",operation);return result;}
  private String required(Map<String,Object>b,String key,int max){Object v=b.get(key);if(v==null||String.valueOf(v).isBlank()||String.valueOf(v).length()>max)throw BusinessException.badRequest("INVALID_"+key.toUpperCase(),key+" is required");return String.valueOf(v).trim();}
  private String normalize(String value){try{return new BigInteger(value.startsWith("0x")?value.substring(2):value,value.startsWith("0x")?16:10).toString(10);}catch(Exception e){throw BusinessException.badRequest("INVALID_CHAIN_ID","Chain ID must be numeric");}}
  private java.time.Instant asInstant(Object x){if(x instanceof java.sql.Timestamp t)return t.toInstant();if(x instanceof java.time.OffsetDateTime o)return o.toInstant();if(x instanceof java.time.Instant i)return i;throw BusinessException.badRequest("INVALID_TIMESTAMP","Timestamp could not be interpreted");}
  private String sha(String value){try{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));}catch(Exception e){throw new IllegalStateException(e);}}
}

package com.skillproof.backend.certification.application;

import com.skillproof.backend.certification.infrastructure.CertificationJdbcRepository;
import com.skillproof.backend.common.application.RequestValues;
import com.skillproof.backend.common.domain.BusinessException;
import com.skillproof.backend.identity.domain.AuthenticatedActor;
import com.skillproof.backend.organization.application.PermissionService;
import com.skillproof.backend.organization.domain.OrganizationAuthority;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class IssuerManagementService {
  private final CertificationJdbcRepository repo;private final PermissionService permissions;private final String chainId;
  public IssuerManagementService(CertificationJdbcRepository repo,PermissionService permissions,@Value("${skillproof.blockchain.chain-id:31337}")String chainId){this.repo=repo;this.permissions=permissions;this.chainId=normalize(chainId);}
  @Transactional public UUID create(AuthenticatedActor actor,UUID org){permissions.requireOrganizationAuthority(actor,org,OrganizationAuthority.ISSUE_CERTIFICATES);if(!repo.organizationApproved(org))throw BusinessException.conflict("ORGANIZATION_NOT_APPROVED","Only approved organizations can apply as issuers");return repo.issuer(org,actor.userId());}
  @Transactional public void addEvidence(AuthenticatedActor actor,UUID app,Map<String,Object> body){UUID org=repo.issuerOrg(app);permissions.requireOrganizationAuthority(actor,org,OrganizationAuthority.ISSUE_CERTIFICATES);UUID media=RequestValues.uuid(body,"mediaAssetId",true);if(!repo.usableMedia(media,actor.userId()))throw BusinessException.forbidden("MEDIA_NOT_USABLE","Issuer evidence must be owned by you or public and available");repo.evidence(app,media,RequestValues.requiredText(body,"evidenceType",40));}
  @Transactional public void submit(AuthenticatedActor actor,UUID app){permissions.requireOrganizationAuthority(actor,repo.issuerOrg(app),OrganizationAuthority.ISSUE_CERTIFICATES);if(repo.issuerEvidenceCount(app)<1)throw BusinessException.badRequest("ISSUER_EVIDENCE_REQUIRED","Add issuer evidence before submitting");if(repo.submitIssuer(app)!=1)throw BusinessException.conflict("ISSUER_NOT_DRAFT","Issuer application is no longer a draft");}
  public List<Map<String,Object>> queue(AuthenticatedActor actor){permissions.requireAdmin(actor);return repo.issuersPending();}
  public List<Map<String,Object>> evidence(AuthenticatedActor actor,UUID applicationId){permissions.requireAdmin(actor);repo.issuerOrg(applicationId);return repo.issuerEvidence(applicationId);}
  @Transactional public void decide(AuthenticatedActor actor,UUID id,Map<String,Object> body){permissions.requireAdmin(actor);if(repo.decideIssuer(id,actor.userId(),RequestValues.bool(body,"approved",false),RequestValues.optionalText(body,"reason",10000))!=1)throw BusinessException.conflict("ISSUER_NOT_PENDING","Issuer application is not pending");}
  @Transactional public Map<String,Object> challenge(AuthenticatedActor actor,UUID app,Map<String,Object> body){permissions.requireOrganizationAuthority(actor,repo.issuerOrg(app),OrganizationAuthority.ISSUE_CERTIFICATES);String address=RequestValues.requiredText(body,"walletAddress",100);if(!address.matches("(?i)0x[0-9a-f]{40}"))throw BusinessException.badRequest("INVALID_WALLET_ADDRESS","Expected an EVM wallet address");String requested=normalize(RequestValues.requiredText(body,"chainId",80));if(!chainId.equals(requested))throw BusinessException.badRequest("CHAIN_ID_NOT_SUPPORTED","Use the configured certificate chain");address=address.toLowerCase(Locale.ROOT);String challenge="SkillProof issuer wallet proof "+UUID.randomUUID()+" for "+address;UUID id=repo.upsertWallet(app,chainId,address,sha(challenge));return Map.of("walletId",id,"chainId",chainId,"walletAddress",address,"challenge",challenge,"expiresInSeconds",600);}
  @Transactional public void verify(AuthenticatedActor actor,UUID id,Map<String,Object> body){Map<String,Object>w=repo.wallet(id);permissions.requireOrganizationAuthority(actor,(UUID)w.get("organization_id"),OrganizationAuthority.ISSUE_CERTIFICATES);if(!chainId.equals(normalize(String.valueOf(w.get("chain_id")))))throw BusinessException.badRequest("CHAIN_ID_NOT_SUPPORTED","Issuer wallet uses a different chain");String challenge=RequestValues.requiredText(body,"challenge",1000),signature=RequestValues.requiredText(body,"signature",256);Object expiry=w.get("challenge_expires_at");if(expiry==null||!instant(expiry).isAfter(java.time.Instant.now())||!MessageDigest.isEqual(String.valueOf(w.get("challenge_hash")).getBytes(StandardCharsets.UTF_8),sha(challenge).getBytes(StandardCharsets.UTF_8)))throw BusinessException.badRequest("WALLET_CHALLENGE_INVALID","Challenge is invalid or expired");if(!EvmMessageVerifier.recoverPersonalSigner(challenge,signature).equalsIgnoreCase(String.valueOf(w.get("wallet_address"))))throw BusinessException.forbidden("WALLET_SIGNATURE_INVALID","Signature does not match issuer wallet");repo.verifyWallet(id);}
  private String normalize(String value){try{return new java.math.BigInteger(value.startsWith("0x")?value.substring(2):value,value.startsWith("0x")?16:10).toString(10);}catch(Exception e){throw BusinessException.badRequest("INVALID_CHAIN_ID","Chain ID must be numeric");}}
  private java.time.Instant instant(Object x){if(x instanceof java.sql.Timestamp t)return t.toInstant();if(x instanceof java.time.OffsetDateTime o)return o.toInstant();if(x instanceof java.time.Instant i)return i;throw BusinessException.badRequest("INVALID_TIMESTAMP","Timestamp could not be interpreted");}
  private String sha(String s){try{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8)));}catch(Exception e){throw new IllegalStateException(e);}}
}

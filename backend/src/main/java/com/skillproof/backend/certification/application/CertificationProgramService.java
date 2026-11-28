package com.skillproof.backend.certification.application;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.skillproof.backend.certification.infrastructure.CertificationJdbcRepository;
import com.skillproof.backend.common.domain.BusinessException;
import com.skillproof.backend.identity.domain.AuthenticatedActor;
import com.skillproof.backend.organization.application.PermissionService;
import com.skillproof.backend.organization.domain.CoursePermission;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CertificationProgramService {
  private final CertificationJdbcRepository repo;private final PermissionService permissions;private final ObjectMapper json;private final String chainId,contract;
  public CertificationProgramService(CertificationJdbcRepository repo,PermissionService permissions,ObjectMapper json,@Value("${skillproof.blockchain.chain-id:31337}")String chainId,@Value("${skillproof.blockchain.contract-address:}")String contract){this.repo=repo;this.permissions=permissions;this.json=json;this.chainId=chainId;this.contract=contract;}
  @Transactional public UUID create(AuthenticatedActor actor,UUID version,Map<String,Object> body){Map<String,Object> course;try{course=repo.courseForVersion(version);}catch(org.springframework.dao.EmptyResultDataAccessException e){throw BusinessException.notFound("COURSE_VERSION_NOT_FOUND","Course version does not exist");}if(course.get("organization_id")==null||!Boolean.TRUE.equals(course.get("certificate_enabled")))throw BusinessException.forbidden("ORGANIZATION_CERTIFICATE_REQUIRED","Only an organization-owned course configured for certification can request issuance");permissions.requireCoursePermission(actor,(UUID)course.get("course_id"),CoursePermission.ISSUE_CERTIFICATES);UUID app;try{app=repo.approvedIssuer((UUID)course.get("organization_id"));repo.walletForApp(app,chainId);}catch(org.springframework.dao.EmptyResultDataAccessException e){throw BusinessException.conflict("ISSUER_WALLET_NOT_READY","Approved issuer wallet is not configured for this chain");}if(contract.isBlank())throw BusinessException.conflict("CERTIFICATE_CONTRACT_NOT_CONFIGURED","Configure the deployed ERC-721 certificate contract before requesting issuance");Object template=body.getOrDefault("credentialTemplate",Map.of());String templateJson=toJson(template);return repo.createProgram((UUID)course.get("organization_id"),version,actor.userId(),app,templateJson,sha(templateJson));}
  @Transactional public void submit(AuthenticatedActor actor,UUID id){permissions.requireCoursePermission(actor,repo.programCourse(id),CoursePermission.ISSUE_CERTIFICATES);if(repo.submitProgram(id)!=1)throw BusinessException.conflict("PROGRAM_NOT_DRAFT","Certification program is no longer a draft");}
  public List<Map<String,Object>> queue(AuthenticatedActor actor){permissions.requireAdmin(actor);return repo.programsPending();}
  public List<Map<String,Object>> listForOrganization(AuthenticatedActor actor,UUID organizationId){
    if(actor==null)throw BusinessException.unauthorized("AUTHENTICATION_REQUIRED","Sign in to view certification programs");
    boolean admin=actor.role()==com.skillproof.backend.identity.domain.UserRole.ADMIN;
    if(!admin&&actor.role()!=com.skillproof.backend.identity.domain.UserRole.ORGANIZER)
      throw BusinessException.forbidden("ORGANIZER_CAPABILITY_REQUIRED","Organizer access is required");
    if(admin)permissions.requireAdmin(actor);
    return repo.programsForOrganization(organizationId,actor.userId(),admin);
  }
  @Transactional public void decide(AuthenticatedActor actor,UUID id,Map<String,Object> body){permissions.requireAdmin(actor);if(repo.decideProgram(id,actor.userId(),Boolean.TRUE.equals(body.get("approved")),body.get("reason")==null?null:String.valueOf(body.get("reason")))!=1)throw BusinessException.conflict("PROGRAM_NOT_PENDING","Certification program is not pending");}
  private String toJson(Object value){try{return json.writeValueAsString(value);}catch(Exception e){throw BusinessException.badRequest("INVALID_CREDENTIAL_TEMPLATE","Credential template must be JSON");}}
  private String sha(String value){try{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));}catch(Exception e){throw new IllegalStateException(e);}}
}

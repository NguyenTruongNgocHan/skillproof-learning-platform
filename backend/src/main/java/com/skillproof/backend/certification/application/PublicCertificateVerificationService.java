package com.skillproof.backend.certification.application;

import com.skillproof.backend.certification.infrastructure.PublicCertificateJdbcRepository;
import com.skillproof.backend.common.domain.BusinessException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Resolves a public credential against its current database and confirmed-chain state. */
@Service
public class PublicCertificateVerificationService {
  private final PublicCertificateJdbcRepository repository;

  public PublicCertificateVerificationService(PublicCertificateJdbcRepository repository) {
    this.repository = repository;
  }

  @Transactional(readOnly = true)
  public Map<String,Object> verify(String credentialId) {
    if (credentialId == null || credentialId.isBlank() || credentialId.length() > 200) {
      throw BusinessException.badRequest("INVALID_CREDENTIAL_ID","credentialId is required and must not exceed 200 characters");
    }
    Map<String,Object> record;
    try { record=repository.findByCredentialId(credentialId.trim()); }
    catch(EmptyResultDataAccessException exception) {
      throw BusinessException.notFound("CERTIFICATE_NOT_FOUND","No certificate matches this credential identifier");
    }
    String certificateStatus=String.valueOf(record.get("certificate_status"));
    if ("ISSUED".equals(certificateStatus) && hasExpired(record.get("expires_at"))) {
      certificateStatus = "EXPIRED";
    }
    String programStatus=String.valueOf(record.get("program_status"));
    String operationStatus=String.valueOf(record.get("issue_operation_status"));
    boolean hasProof=record.get("token_id")!=null&&record.get("contract_address")!=null&&record.get("anchored_at")!=null;
    boolean valid="ISSUED".equals(certificateStatus)&&"APPROVED".equals(programStatus)
        &&"CONFIRMED".equals(operationStatus)&&hasProof;
    String proofStatus=hasProof&&"CONFIRMED".equals(operationStatus)?"CONFIRMED":operationStatus;

    Map<String,Object> result=new LinkedHashMap<>();
    result.put("credentialId",record.get("credential_id"));
    result.put("certificateStatus",certificateStatus);
    String verificationStatus=valid?"VERIFIED":("REVOKED".equals(certificateStatus)?"REVOKED":("EXPIRED".equals(certificateStatus)?"EXPIRED":"NOT_VERIFIED"));
    result.put("verificationStatus",verificationStatus);
    result.put("valid",valid);
    result.put("courseTitle",record.get("course_title"));
    result.put("courseVersion",record.get("course_version_no"));
    result.put("organizationName",record.get("organization_name"));
    result.put("issuedAt",record.get("issued_at"));
    result.put("expiresAt",record.get("expires_at"));
    result.put("revokedAt",record.get("revoked_at"));
    result.put("proofStatus",proofStatus);
    result.put("credentialHash",record.get("credential_hash"));
    result.put("chainId",record.get("chain_id"));
    result.put("contractAddress",record.get("contract_address"));
    result.put("tokenId",record.get("token_id"));
    result.put("metadataUri",record.get("metadata_uri"));
    result.put("anchoredAt",record.get("anchored_at"));
    return result;
  }

  private boolean hasExpired(Object value) {
    if (value == null) return false;
    Instant expiresAt;
    if (value instanceof Instant instant) expiresAt = instant;
    else if (value instanceof Timestamp timestamp) expiresAt = timestamp.toInstant();
    else if (value instanceof OffsetDateTime offsetDateTime) expiresAt = offsetDateTime.toInstant();
    else throw new IllegalStateException("Certificate expiry timestamp has an unsupported type");
    return !expiresAt.isAfter(Instant.now());
  }
}

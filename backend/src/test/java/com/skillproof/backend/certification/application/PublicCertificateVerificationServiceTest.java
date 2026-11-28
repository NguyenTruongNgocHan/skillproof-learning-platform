package com.skillproof.backend.certification.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.mock;

import com.skillproof.backend.certification.infrastructure.PublicCertificateJdbcRepository;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

class PublicCertificateVerificationServiceTest {
  private final PublicCertificateJdbcRepository repository=mock(PublicCertificateJdbcRepository.class);

  @Test
  void reportsVerifiedOnlyForIssuedApprovedCertificateWithConfirmedProof() {
    when(repository.findByCredentialId("credential-1")).thenReturn(record("ISSUED","APPROVED","CONFIRMED",true));

    Map<String,Object> response=new PublicCertificateVerificationService(repository).verify(" credential-1 ");

    assertTrue((Boolean)response.get("valid"));
    assertEquals("VERIFIED",response.get("verificationStatus"));
  }

  @Test
  void reportsNotVerifiedWhenOnChainOperationOrProofIsMissing() {
    when(repository.findByCredentialId("credential-2")).thenReturn(record("ISSUED","APPROVED","SUBMITTED",false));

    Map<String,Object> response=new PublicCertificateVerificationService(repository).verify("credential-2");

    assertFalse((Boolean)response.get("valid"));
    assertEquals("NOT_VERIFIED",response.get("verificationStatus"));
  }

  @Test
  void reportsExpiredWhenValidityWindowHasElapsedEvenBeforeWorkerUpdatesStatus() {
    Map<String,Object> row = record("ISSUED", "APPROVED", "CONFIRMED", true);
    row.put("expires_at", Instant.now().minusSeconds(1));
    when(repository.findByCredentialId("credential-3")).thenReturn(row);

    Map<String,Object> response = new PublicCertificateVerificationService(repository).verify("credential-3");

    assertFalse((Boolean) response.get("valid"));
    assertEquals("EXPIRED", response.get("certificateStatus"));
    assertEquals("EXPIRED", response.get("verificationStatus"));
  }

  private Map<String,Object> record(String status,String program,String operation,boolean proof) {
    Map<String,Object> result=new HashMap<>();
    result.put("credential_id","credential");result.put("certificate_status",status);result.put("program_status",program);
    result.put("issue_operation_status",operation);result.put("token_id",proof?"10":null);
    result.put("contract_address",proof?"0xabc":null);result.put("anchored_at",proof?Instant.parse("2026-01-01T00:00:00Z"):null);
    result.put("credential_hash","hash");result.put("chain_id","31337");result.put("metadata_uri","ipfs://meta");
    result.put("course_title","Course");result.put("course_version_no",1);result.put("organization_name","Org");
    return result;
  }
}

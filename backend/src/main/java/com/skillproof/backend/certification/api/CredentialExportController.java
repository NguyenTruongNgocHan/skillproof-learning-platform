package com.skillproof.backend.certification.api;

import static com.skillproof.backend.common.feature.FeatureSupport.*;

import com.skillproof.backend.certification.application.CertificateService;
import com.skillproof.backend.identity.contract.IdentityAccessQuery;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
public class CredentialExportController {
  private final JdbcTemplate db;
  private final IdentityAccessQuery users;
  private final CertificateService certificates;
  private final String frontend;

  public CredentialExportController(
      JdbcTemplate d,
      IdentityAccessQuery u,
      CertificateService c,
      @Value("${skillproof.organization.frontend-url:http://localhost:5173}") String frontend) {
    db = d;
    users = u;
    certificates = c;
    this.frontend = frontend;
  }

  @GetMapping("/me/certificates/{id}/credential")
  public Map<String, Object> export(Authentication a, @PathVariable UUID id) {
    UUID actor = (UUID) a.getPrincipal();
    allow(users.isActiveLearner(actor));
    var c =
        db.queryForMap("select id from certificate where id=? and learner_user_id=?", id, actor);
    return Map.of(
        "credential",
        db.queryForMap(
            "select"
                + " certificate_id,canonical_payload,credential_hash,schema_version,expires_at,template_id"
                + " from certificate_credential where certificate_id=?",
            id),
        "proofs",
        db.queryForList(
            "select"
                + " action,status,transaction_hash,chain_id,contract_address,block_number,confirmed_at"
                + " from credential_proof_job where certificate_id=?",
            id),
        "verificationUrl",
        frontend
            + "/verify/"
            + db.queryForObject(
                "select serial_number from certificate where id=?", String.class, id));
  }

  @GetMapping("/public/certificates/{serial}/qr")
  public ResponseEntity<Void> qrTarget(@PathVariable String serial) {
    certificates.verify(serial);
    return ResponseEntity.status(303)
        .location(java.net.URI.create(frontend + "/verify/" + serial))
        .build();
  }
}

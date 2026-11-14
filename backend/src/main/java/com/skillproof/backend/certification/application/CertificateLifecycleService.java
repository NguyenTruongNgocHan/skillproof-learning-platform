package com.skillproof.backend.certification.application;

import static com.skillproof.backend.common.feature.FeatureSupport.*;

import com.skillproof.backend.blockchain.contract.CredentialProofPort;
import com.skillproof.backend.certification.domain.Certificate;
import java.time.*;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import tools.jackson.databind.ObjectMapper;

@Service
public class CertificateLifecycleService {
  private final JdbcTemplate db;
  private final ObjectMapper json;
  private final org.springframework.beans.factory.ObjectProvider<CredentialProofPort> chain;

  public CertificateLifecycleService(
      JdbcTemplate d,
      ObjectMapper j,
      org.springframework.beans.factory.ObjectProvider<CredentialProofPort> c) {
    db = d;
    json = j;
    chain = c;
  }

  private String payload(Certificate c, Instant expires, UUID actor, UUID template) {
    var data = new TreeMap<String, Object>();
    data.put("schema", "skillproof.credential.v2");
    data.put("templateId", template == null ? null : template.toString());
    data.put(
        "templateHash",
        template == null
            ? null
            : db.queryForObject(
                "select template_hash from certificate_template_version where id=?",
                String.class,
                template));
    data.put("certificateId", c.id().toString());
    data.put("serial", c.serialNumber());
    data.put("holder", hash("skillproof:holder:" + c.learnerUserId()));
    data.put("organizationId", c.organizationId().toString());
    data.put("programId", c.certificationProgramId().toString());
    data.put("eligibilityId", c.eligibilityId().toString());
    data.put("programName", c.programName());
    data.put("issuerName", c.issuerName());
    data.put("courseVersionId", c.courseVersionId().toString());
    data.put("issuedAt", c.issuedAt().toString());
    data.put("expiresAt", expires == null ? null : expires.toString());
    data.put("issuedBy", actor.toString());
    try {
      return json.writeValueAsString(data);
    } catch (Exception e) {
      throw new IllegalStateException(e);
    }
  }

  @Transactional(propagation = Propagation.MANDATORY)
  public Certificate issued(Certificate c, UUID actor) {
    var p =
        db.queryForList(
            "select valid_days,template_id from certificate_program_policy where program_id=?",
            c.certificationProgramId());
    Integer days = p.isEmpty() ? null : (Integer) p.getFirst().get("valid_days");
    Instant expiry = days == null ? null : c.issuedAt().plus(Duration.ofDays(days));
    UUID template = p.isEmpty() ? null : id(p.getFirst(), "template_id");
    String canonical = payload(c, expiry, actor, template);
    db.update(
        "insert into"
            + " certificate_credential(certificate_id,issued_by,expires_at,template_id,canonical_payload,credential_hash)"
            + " values(?,?,?,?,?,?)",
        c.id(),
        actor,
        expiry == null ? null : java.sql.Timestamp.from(expiry),
        template,
        canonical,
        hash(canonical));
    db.update(
        "insert into certificate_status_event(id,certificate_id,action,actor_id)"
            + " values(?,?,'ISSUED',?)",
        UUID.randomUUID(),
        c.id(),
        actor);
    db.update(
        "insert into credential_proof_job(id,certificate_id,action) values(?,?,'ISSUE')",
        UUID.randomUUID(),
        c.id());
    return c;
  }

  @Transactional(propagation = Propagation.MANDATORY)
  public void revoked(Certificate c, UUID actor, String reason) {
    db.update(
        "insert into certificate_status_event(id,certificate_id,action,actor_id,reason)"
            + " values(?,?,'REVOKED',?,?) on conflict(certificate_id,action) do nothing",
        UUID.randomUUID(),
        c.id(),
        actor,
        reason);
    if (db.queryForObject(
            "select count(*) from certificate_credential where certificate_id=?",
            Integer.class,
            c.id())
        > 0)
      db.update(
          "insert into credential_proof_job(id,certificate_id,action) values(?,?,'REVOKE') on"
              + " conflict(certificate_id,action) do nothing",
          UUID.randomUUID(),
          c.id());
  }

  public boolean expired(UUID certificate) {
    return db.queryForObject(
            "select count(*) from certificate_credential where certificate_id=? and"
                + " expires_at<=now()",
            Integer.class,
            certificate)
        > 0;
  }

  public Map<String, Object> verify(Certificate c) {
    Map<String, Object> out = new LinkedHashMap<>();
    out.put("serialNumber", c.serialNumber());
    out.put("issuerName", c.issuerName());
    out.put(
        "issuerCurrentStatus",
        db.queryForObject(
            "select status from organization where id=?", String.class, c.organizationId()));
    out.put("programName", c.programName());
    out.put("courseVersionId", c.courseVersionId());
    out.put("issuedAt", c.issuedAt());
    out.put("holderReference", hash("skillproof:holder:" + c.learnerUserId()));
    out.put("verifiedAt", Instant.now());
    out.put("signingModel", "ORGANIZATION_EXTERNAL_WALLET");
    String status =
        c.status() == Certificate.Status.REVOKED
            ? "REVOKED"
            : expired(c.id()) ? "EXPIRED" : "VALID";
    out.put("recordStatus", status);
    out.put("certificateStatus", status.equals("VALID") ? "PENDING_SIGNATURE" : status);
    out.put(
        "issuanceStatus",
        db.queryForList(
            "select action,status,transaction_hash from credential_proof_job where certificate_id=?"
                + " order by created_at",
            c.id()));
    var rows =
        db.queryForList("select * from certificate_credential where certificate_id=?", c.id());
    if (rows.isEmpty()) {
      out.put("proofStatus", "LEGACY_NOT_ANCHORED");
      out.put("verificationStatus", status.equals("VALID") ? "PROOF_MISSING" : status);
      return out;
    }
    var r = rows.getFirst();
    Instant expiry =
        r.get("expires_at") == null ? null : ((java.sql.Timestamp) r.get("expires_at")).toInstant();
    String actual = hash(payload(c, expiry, id(r, "issued_by"), id(r, "template_id")));
    boolean integrity =
        actual.equals(r.get("credential_hash"))
            && actual.equals(hash((String) r.get("canonical_payload")));
    out.put("integrityStatus", integrity ? "MATCH" : "MISMATCH");
    out.put("credentialHash", r.get("credential_hash"));
    out.put("canonicalizationVersion", r.get("schema_version"));
    out.put("expiresAt", expiry);
    if (!integrity) {
      out.put("verificationStatus", "INTEGRITY_MISMATCH");
      return out;
    }
    var gateway = chain.getIfAvailable();
    if (gateway == null) {
      out.put("proofStatus", "AWAITING_ORGANIZATION_SIGNATURE_OR_CONFIGURATION");
      out.put("verificationStatus", status.equals("VALID") ? "PROOF_PENDING" : status);
      return out;
    }
    try {
      var proof = gateway.read(hash(c.id().toString()));
      boolean match =
          proof.exists()
              && actual.equals(proof.hash())
              && hash(c.organizationId().toString()).equals(proof.issuer())
              && proof.expiresAt() == (expiry == null ? 0 : expiry.getEpochSecond());
      boolean confirmed =
          db.queryForObject(
                  "select count(*) from credential_proof_job where certificate_id=? and"
                      + " action='ISSUE' and status='CONFIRMED' and chain_id=? and"
                      + " lower(contract_address)=lower(?)",
                  Integer.class,
                  c.id(),
                  gateway.chainId(),
                  gateway.contractAddress())
              == 1;
      if (status.equals("VALID"))
        out.put(
            "certificateStatus",
            proof.revoked()
                ? "REVOKED"
                : match && confirmed
                    ? "VALID"
                    : proof.exists() ? "PENDING_CONFIRMATIONS" : "PENDING_SIGNATURE");
      out.put("chainId", gateway.chainId());
      out.put("contractAddress", gateway.contractAddress());
      out.put(
          "proofStatus",
          !proof.exists()
              ? "MISSING"
              : match && confirmed ? "CONFIRMED" : match ? "PENDING" : "MISMATCH");
      out.put(
          "verificationStatus",
          !status.equals("VALID")
              ? status
              : !proof.exists()
                  ? "PROOF_MISSING"
                  : !match
                      ? "INTEGRITY_MISMATCH"
                      : proof.revoked()
                          ? "CHAIN_REVOKED"
                          : confirmed ? "VERIFIED" : "PROOF_PENDING");
    } catch (RuntimeException e) {
      out.put("proofStatus", "CHAIN_UNAVAILABLE");
      out.put("verificationStatus", status.equals("VALID") ? "CHAIN_UNAVAILABLE" : status);
    }
    return out;
  }
}

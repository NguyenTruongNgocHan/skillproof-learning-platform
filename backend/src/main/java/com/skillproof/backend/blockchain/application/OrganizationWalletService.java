package com.skillproof.backend.blockchain.application;

import static com.skillproof.backend.common.feature.FeatureSupport.*;

import com.skillproof.backend.blockchain.contract.CredentialProofPort;
import com.skillproof.backend.blockchain.domain.WalletSignature;
import com.skillproof.backend.identity.contract.IdentityAccessQuery;
import com.skillproof.backend.operations.contract.ActivityJournal;
import com.skillproof.backend.organization.contract.*;
import java.time.*;
import java.util.*;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OrganizationWalletService {
  @org.springframework.beans.factory.annotation.Autowired
  private IssuerAuthorizationQuery issuerAuthority;

  private final JdbcTemplate db;
  private final IdentityAccessQuery users;
  private final OrganizationApplicationAccessQuery owners;
  private final OrganizationAuthorityQuery members;
  private final ScopedAuthorityQuery rights;
  private final ActivityJournal audit;
  private final ObjectProvider<CredentialProofPort> gateway;

  public OrganizationWalletService(
      JdbcTemplate d,
      IdentityAccessQuery u,
      OrganizationApplicationAccessQuery o,
      OrganizationAuthorityQuery m,
      ScopedAuthorityQuery r,
      ActivityJournal a,
      ObjectProvider<CredentialProofPort> g) {
    db = d;
    users = u;
    owners = o;
    members = m;
    rights = r;
    audit = a;
    gateway = g;
  }

  public List<Map<String, Object>> signingQueue(UUID actor, UUID org, int page) {
    allow(users.isActiveOrganizer(actor) && members.activeMember(org, actor));
    check(page >= 0 && page <= 100000, "PAGE_INVALID");
    var rows =
        db.queryForList(
            "select j.id"
                + " job_id,j.certificate_id,j.action,j.status,j.transaction_hash,j.last_error,c.serial_number,v.course_id"
                + " from credential_proof_job j join certificate c on c.id=j.certificate_id join"
                + " course_version v on v.id=c.course_version_id where c.organization_id=? and"
                + " j.status<>'CONFIRMED' and j.status<>'CANCELLED' order by j.created_at limit 50"
                + " offset ?",
            org,
            (long) page * 50);
    return rows.stream()
        .filter(
            row ->
                rights.allowed(
                    actor,
                    org,
                    "ISSUE".equals(row.get("action")) ? "CERTIFICATE_ISSUE" : "CERTIFICATE_REVOKE",
                    "COURSE",
                    id(row, "course_id")))
        .toList();
  }

  public List<Map<String, Object>> pending(UUID actor) {
    admin(actor);
    return db.queryForList(
        "select id,organization_id,wallet_address,status,chain_id,contract_address,created_at from"
            + " organization_wallet_binding where status in('REQUESTED','AUTHORIZING') order by"
            + " created_at limit 100");
  }

  public Map<String, Object> status(UUID actor, UUID intent) {
    var i = db.queryForMap("select * from wallet_transaction_intent where id=?", intent);
    if (i.get("binding_id") != null) {
      var b =
          db.queryForMap(
              "select organization_id from organization_wallet_binding where id=?",
              i.get("binding_id"));
      allow(
          users.isActiveAdmin(actor)
              || (users.isActiveOrganizer(actor)
                  && members.activeMember(id(b, "organization_id"), actor)));
    } else {
      var c =
          db.queryForMap(
              "select c.organization_id,v.course_id,j.action from credential_proof_job j join"
                  + " certificate c on c.id=j.certificate_id join course_version v on"
                  + " v.id=c.course_version_id where j.id=?",
              i.get("proof_job_id"));
      allow(
          users.isActiveAdmin(actor)
              || rights.allowed(
                  actor,
                  id(c, "organization_id"),
                  "ISSUE".equals(c.get("action")) ? "CERTIFICATE_ISSUE" : "CERTIFICATE_REVOKE",
                  "COURSE",
                  id(c, "course_id")));
    }
    return Map.of(
        "intent",
        i,
        "attempts",
        db.queryForList(
            "select transaction_hash,status,last_error,created_at,checked_at from"
                + " wallet_transaction_attempt where intent_id=? order by created_at",
            intent));
  }

  private CredentialProofPort chain() {
    var c = gateway.getIfAvailable();
    check(c != null, "BLOCKCHAIN_NOT_CONFIGURED");
    return c;
  }

  private void owner(UUID actor, UUID org) {
    allow(users.isActiveOrganizer(actor) && owners.isOwner(org, actor));
  }

  private void admin(UUID actor) {
    allow(users.isActiveAdmin(actor));
  }

  @Transactional
  public Map<String, Object> challenge(UUID actor, UUID org, String address) {
    owner(actor, org);
    String wallet = WalletSignature.address(address);
    var c = chain();
    check(!wallet.equals(c.administrator()), "SEPARATE_ORGANIZATION_AND_REGISTRY_WALLETS_REQUIRED");
    UUID id = UUID.randomUUID();
    Instant expires = Instant.now().plusSeconds(300);
    String nonce = token();
    String message =
        "SkillProof organization wallet ownership\nOrganization: "
            + org
            + "\nAccount: "
            + actor
            + "\nAddress: "
            + wallet
            + "\nChain ID: "
            + c.chainId()
            + "\nRegistry: "
            + c.contractAddress()
            + "\nChallenge: "
            + id
            + "\nNonce: "
            + nonce
            + "\nExpires: "
            + expires
            + "\nThis signature links a wallet. It does not transfer funds.";
    check(
        db.queryForObject(
                "select count(*) from wallet_ownership_challenge where actor_id=? and"
                    + " created_at>now()-interval '1 minute'",
                Integer.class,
                actor)
            < 5,
        "WALLET_CHALLENGE_RATE_LIMIT");
    db.update(
        "insert into"
            + " wallet_ownership_challenge(id,organization_id,actor_id,wallet_address,chain_id,contract_address,message,expires_at)"
            + " values(?,?,?,?,?,?,?,?)",
        id,
        org,
        actor,
        wallet,
        c.chainId(),
        c.contractAddress(),
        message,
        java.sql.Timestamp.from(expires));
    return Map.of(
        "challengeId",
        id,
        "message",
        message,
        "expiresAt",
        expires,
        "signingMethod",
        "personal_sign");
  }

  @Transactional
  public UUID prove(UUID actor, UUID expectedOrganization, UUID challenge, String signature) {
    var row =
        db.queryForMap("select * from wallet_ownership_challenge where id=? for update", challenge);
    UUID org = id(row, "organization_id");
    check(org.equals(expectedOrganization), "WALLET_ORGANIZATION_MISMATCH");
    owner(actor, org);
    allow(actor.equals(row.get("actor_id")));
    check(
        row.get("consumed_at") == null
            && ((java.sql.Timestamp) row.get("expires_at")).toInstant().isAfter(Instant.now()),
        "WALLET_CHALLENGE_EXPIRED");
    var c = chain();
    check(
        ((Number) row.get("chain_id")).longValue() == c.chainId()
            && c.contractAddress().equals(row.get("contract_address")),
        "WALLET_NETWORK_CHANGED");
    check(
        WalletSignature.verifies(
            (String) row.get("message"), signature, (String) row.get("wallet_address")),
        "WALLET_SIGNATURE_INVALID");
    db.queryForMap("select id from organization where id=? for update", org);
    check(
        db.queryForObject(
                "select count(*) from organization_wallet_binding where organization_id=? and"
                    + " chain_id=? and contract_address=? and status in('REQUESTED','AUTHORIZING')",
                Integer.class,
                org,
                c.chainId(),
                c.contractAddress())
            == 0,
        "WALLET_REQUEST_PENDING");
    String requestedWallet = (String) row.get("wallet_address");
    db.queryForObject(
        "select pg_advisory_xact_lock(hashtextextended(?,0))",
        Object.class,
        c.chainId() + ":" + c.contractAddress() + ":" + requestedWallet);
    check(
        db.queryForObject(
                "select count(*) from organization_wallet_binding where wallet_address=? and"
                    + " chain_id=? and contract_address=? and status"
                    + " in('REQUESTED','AUTHORIZING','ACTIVE')",
                Integer.class,
                requestedWallet,
                c.chainId(),
                c.contractAddress())
            == 0,
        "WALLET_ALREADY_BOUND_OR_PENDING");
    UUID binding = UUID.randomUUID();
    db.update(
        "insert into"
            + " organization_wallet_binding(id,organization_id,wallet_address,chain_id,contract_address,requested_by,challenge_id)"
            + " values(?,?,?,?,?,?,?)",
        binding,
        org,
        row.get("wallet_address"),
        c.chainId(),
        c.contractAddress(),
        actor,
        challenge);
    db.update("update wallet_ownership_challenge set consumed_at=now() where id=?", challenge);
    audit.record(
        actor, org, "ISSUER_WALLET_PROVED", binding, "Awaiting administrator wallet authorization");
    return binding;
  }

  public List<Map<String, Object>> list(UUID actor, UUID org) {
    allow(
        users.isActiveAdmin(actor)
            || (users.isActiveOrganizer(actor) && members.activeMember(org, actor)));
    return db.queryForList(
        "select"
            + " id,organization_id,wallet_address,chain_id,contract_address,status,requested_by,reviewed_by,review_reason,created_at,activated_at,chain_last_error"
            + " from organization_wallet_binding where organization_id=? order by created_at desc",
        org);
  }

  @Transactional
  public void reject(UUID actor, UUID binding, String reason) {
    admin(actor);
    check(
        db.update(
                "update organization_wallet_binding set"
                    + " status='REJECTED',reviewed_by=?,review_reason=? where id=? and"
                    + " status='REQUESTED'",
                actor,
                text(reason, 1000),
                binding)
            == 1,
        "WALLET_REQUEST_NOT_REJECTABLE");
    audit.record(actor, null, "ISSUER_WALLET_REJECTED", binding, reason);
  }

  @Transactional
  public UUID suspend(UUID actor, UUID org, String reason) {
    admin(actor);
    var c = chain();
    db.queryForMap("select id from organization where id=? for update", org);
    check(
        db.queryForObject(
                "select count(*) from organization_wallet_binding where organization_id=? and"
                    + " chain_id=? and contract_address=? and status in('REQUESTED','AUTHORIZING')",
                Integer.class,
                org,
                c.chainId(),
                c.contractAddress())
            == 0,
        "WALLET_REQUEST_PENDING");
    UUID id = UUID.randomUUID();
    db.update(
        "insert into"
            + " organization_wallet_binding(id,organization_id,wallet_address,chain_id,contract_address,status,requested_by,reviewed_by,review_reason)"
            + " values(?,?,?,?,?,'REQUESTED',?,?,?)",
        id,
        org,
        "0x0000000000000000000000000000000000000000",
        c.chainId(),
        c.contractAddress(),
        actor,
        actor,
        text(reason, 1000));
    audit.record(actor, org, "ISSUER_WALLET_SUSPENSION_REQUESTED", id, reason);
    return id;
  }

  @Transactional
  public Map<String, Object> authorize(UUID actor, UUID binding, String reason) {
    admin(actor);
    var c = chain();
    var b =
        db.queryForMap("select * from organization_wallet_binding where id=? for update", binding);
    check(Set.of("REQUESTED", "AUTHORIZING").contains(b.get("status")), "WALLET_REQUEST_CLOSED");
    check(
        ((Number) b.get("chain_id")).longValue() == c.chainId()
            && c.contractAddress().equals(b.get("contract_address")),
        "WALLET_NETWORK_CHANGED");
    UUID org = id(b, "organization_id");
    String wallet = (String) b.get("wallet_address");
    if (!wallet.equals("0x0000000000000000000000000000000000000000")) {
      issuerAuthority.requireAuthorized(org);
      check(
          db.queryForObject(
                  "select count(*) from organization where id=? and status='APPROVED'",
                  Integer.class,
                  org)
              == 1,
          "ORGANIZATION_NOT_APPROVED");
    }
    long nonce = c.authorizationNonce(hash(org.toString()));
    Instant expires = Instant.now().plusSeconds(900);
    String input =
        c.authorizationData(hash(org.toString()), wallet, nonce, expires.getEpochSecond());
    db.update(
        "update organization_wallet_binding set status='AUTHORIZING',reviewed_by=?,review_reason=?"
            + " where id=?",
        actor,
        text(reason, 1000),
        binding);
    audit.record(actor, org, "ISSUER_WALLET_AUTHORIZATION_PREPARED", binding, reason);
    return intent(actor, binding, null, c.administrator(), input, expires, c);
  }

  @Transactional
  public Map<String, Object> prepareProof(UUID actor, UUID certificate, String action) {
    check(Set.of("ISSUE", "REVOKE").contains(action), "PROOF_ACTION");
    var c = chain();
    var row =
        db.queryForMap(
            "select c.organization_id,c.status,v.course_id,k.credential_hash,k.expires_at from"
                + " certificate c join course_version v on v.id=c.course_version_id join"
                + " certificate_credential k on k.certificate_id=c.id where c.id=?",
            certificate);
    UUID org = id(row, "organization_id");
    rights.require(
        actor,
        org,
        action.equals("ISSUE") ? "CERTIFICATE_ISSUE" : "CERTIFICATE_REVOKE",
        "COURSE",
        id(row, "course_id"));
    if (action.equals("ISSUE")) {
      issuerAuthority.requireAuthorized(org);
      check(!"REVOKED".equals(row.get("status")), "CERTIFICATE_REVOKED");
    } else check("REVOKED".equals(row.get("status")), "REVOKE_CERTIFICATE_FIRST");
    var jobs =
        db.queryForList(
            "select * from credential_proof_job where certificate_id=? and action=? for update",
            certificate,
            action);
    check(!jobs.isEmpty(), "PROOF_JOB_MISSING");
    var job = jobs.getFirst();
    check(!"CONFIRMED".equals(job.get("status")), "PROOF_ALREADY_CONFIRMED");
    String signer = c.signer(hash(org.toString()));
    check(
        !signer.equals("0x0000000000000000000000000000000000000000"),
        "ISSUER_WALLET_NOT_AUTHORIZED");
    check(
        db.queryForObject(
                "select count(*) from organization_wallet_binding where organization_id=? and"
                    + " wallet_address=? and chain_id=? and contract_address=? and status='ACTIVE'",
                Integer.class,
                org,
                signer,
                c.chainId(),
                c.contractAddress())
            == 1,
        "WALLET_BINDING_NOT_ACTIVE");
    if (action.equals("REVOKE"))
      check(c.read(hash(certificate.toString())).exists(), "ISSUE_PROOF_MUST_CONFIRM_FIRST");
    Instant expires = Instant.now().plusSeconds(900);
    long expiry =
        row.get("expires_at") == null
            ? 0
            : ((java.sql.Timestamp) row.get("expires_at")).toInstant().getEpochSecond();
    String input =
        action.equals("ISSUE")
            ? c.issueData(
                hash(certificate.toString()),
                (String) row.get("credential_hash"),
                hash(org.toString()),
                expiry,
                expires.getEpochSecond())
            : c.revokeData(hash(certificate.toString()));
    return intent(actor, null, id(job, "id"), signer, input, expires, c);
  }

  private Map<String, Object> intent(
      UUID actor,
      UUID binding,
      UUID job,
      String from,
      String input,
      Instant expires,
      CredentialProofPort c) {
    UUID id = UUID.randomUUID();
    db.update(
        "insert into"
            + " wallet_transaction_intent(id,binding_id,proof_job_id,prepared_by,expected_signer,chain_id,contract_address,calldata,expires_at)"
            + " values(?,?,?,?,?,?,?,?,?)",
        id,
        binding,
        job,
        actor,
        from,
        c.chainId(),
        c.contractAddress(),
        input,
        java.sql.Timestamp.from(expires));
    return Map.of(
        "intentId",
        id,
        "expiresAt",
        expires,
        "transaction",
        Map.of(
            "from",
            from,
            "to",
            c.contractAddress(),
            "data",
            input,
            "value",
            "0x0",
            "chainId",
            "0x" + Long.toHexString(c.chainId())),
        "signingMethod",
        "eth_sendTransaction");
  }

  @Transactional
  public void submitted(UUID actor, UUID intent, String transaction) {
    check(
        transaction != null && transaction.matches("0x[0-9a-fA-F]{64}"),
        "TRANSACTION_HASH_INVALID");
    var row =
        db.queryForMap("select * from wallet_transaction_intent where id=? for update", intent);
    if (row.get("binding_id") != null) admin(actor);
    else {
      var context =
          db.queryForMap(
              "select c.organization_id,v.course_id,j.action from credential_proof_job j join"
                  + " certificate c on c.id=j.certificate_id join course_version v on"
                  + " v.id=c.course_version_id where j.id=?",
              row.get("proof_job_id"));
      rights.require(
          actor,
          id(context, "organization_id"),
          "ISSUE".equals(context.get("action")) ? "CERTIFICATE_ISSUE" : "CERTIFICATE_REVOKE",
          "COURSE",
          id(context, "course_id"));
    }
    var c = chain();
    check(
        ((Number) row.get("chain_id")).longValue() == c.chainId()
            && c.contractAddress().equals(row.get("contract_address")),
        "WALLET_NETWORK_CHANGED");
    check(
        ((java.sql.Timestamp) row.get("expires_at")).toInstant().isAfter(Instant.now())
            || c.confirmed(transaction),
        "SIGNING_INTENT_EXPIRED_PREPARE_AGAIN");
    check(
        c.transactionMatches(
            transaction, (String) row.get("expected_signer"), (String) row.get("calldata")),
        "TRANSACTION_CONTEXT_MISMATCH_OR_NOT_VISIBLE");
    db.update(
        "insert into wallet_transaction_attempt(id,intent_id,transaction_hash,submitted_by)"
            + " values(?,?,?,?) on conflict(transaction_hash) do nothing",
        UUID.randomUUID(),
        intent,
        transaction.toLowerCase(Locale.ROOT),
        actor);
    check(
        db.queryForObject(
                "select count(*) from wallet_transaction_attempt where intent_id=? and"
                    + " transaction_hash=?",
                Integer.class,
                intent,
                transaction.toLowerCase(Locale.ROOT))
            == 1,
        "TRANSACTION_ALREADY_LINKED");
    db.update(
        "update wallet_transaction_intent set status='SUBMITTED' where id=? and"
            + " status<>'CONFIRMED'",
        intent);
    if (row.get("proof_job_id") != null)
      db.update(
          "update credential_proof_job set"
              + " status='SUBMITTED',transaction_hash=?,chain_id=?,contract_address=?,submitted_at=coalesce(submitted_at,now()),next_attempt_at=now()"
              + " where id=? and status<>'CONFIRMED'",
          transaction.toLowerCase(Locale.ROOT),
          c.chainId(),
          c.contractAddress(),
          row.get("proof_job_id"));
    audit.record(actor, null, "WALLET_TRANSACTION_REPORTED", intent, transaction);
  }
}

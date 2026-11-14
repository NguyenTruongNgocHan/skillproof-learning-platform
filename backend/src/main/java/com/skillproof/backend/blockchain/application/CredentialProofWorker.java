package com.skillproof.backend.blockchain.application;

import static com.skillproof.backend.common.feature.FeatureSupport.*;

import com.skillproof.backend.blockchain.contract.CredentialProofPort;
import java.util.*;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/** Reconciles user-signed transactions; never signs, resends, funds or replaces a transaction. */
@Service
public class CredentialProofWorker {
  private final JdbcTemplate db;
  private final javax.sql.DataSource source;
  private final ObjectProvider<CredentialProofPort> gateway;
  private final TransactionTemplate tx;
  private final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(getClass());

  public CredentialProofWorker(
      JdbcTemplate d,
      javax.sql.DataSource s,
      ObjectProvider<CredentialProofPort> g,
      PlatformTransactionManager manager) {
    db = d;
    source = s;
    gateway = g;
    tx = new TransactionTemplate(manager);
  }

  @Scheduled(fixedDelayString = "${skillproof.blockchain.poll-ms:5000}")
  public void tick() {
    var chain = gateway.getIfAvailable();
    if (chain == null) return;
    try (var lease = source.getConnection();
        var statement = lease.prepareStatement("select pg_try_advisory_lock(924016)")) {
      try (var found = statement.executeQuery()) {
        if (!found.next() || !found.getBoolean(1)) return;
      }
      try {
        recoverBindings(chain);
        attempts(chain);
        proofs(chain);
      } finally {
        try (var unlock = lease.prepareStatement("select pg_advisory_unlock(924016)")) {
          unlock.execute();
        }
      }
    } catch (Exception e) {
      log.warn("Wallet proof reconciliation remains pending: {}", e.getClass().getSimpleName());
    }
  }

  private void recoverBindings(CredentialProofPort c) {
    // The wallet may have broadcast successfully before its browser lost the HTTP response.
    for (var b :
        db.queryForList(
            "select * from organization_wallet_binding where status='AUTHORIZING' and chain_id=?"
                + " and contract_address=? and next_check_at<=now() order by next_check_at limit"
                + " 50",
            c.chainId(),
            c.contractAddress())) {
      try {
        String signer = c.signer(hash(id(b, "organization_id").toString()));
        if (signer.equals(b.get("wallet_address")))
          tx.executeWithoutResult(
              t -> {
                db.queryForMap(
                    "select id from organization where id=? for update", b.get("organization_id"));
                var current =
                    db.queryForMap(
                        "select status from organization_wallet_binding where id=? for update",
                        b.get("id"));
                if (!"AUTHORIZING".equals(current.get("status"))) return;
                db.update(
                    "update organization_wallet_binding set status='SUPERSEDED' where"
                        + " organization_id=? and chain_id=? and contract_address=? and"
                        + " status='ACTIVE' and id<>?",
                    b.get("organization_id"),
                    c.chainId(),
                    c.contractAddress(),
                    b.get("id"));
                db.update(
                    "update organization_wallet_binding set"
                        + " status=?,activated_at=now(),chain_last_error=null where id=?",
                    signer.equals("0x0000000000000000000000000000000000000000")
                        ? "SUSPENDED"
                        : "ACTIVE",
                    b.get("id"));
              });
        else
          db.update(
              "update organization_wallet_binding set next_check_at=now()+interval '30"
                  + " seconds',chain_last_error='ADMIN_WALLET_AUTHORIZATION_REQUIRED' where id=?",
              b.get("id"));
      } catch (RuntimeException e) {
        db.update(
            "update organization_wallet_binding set next_check_at=now()+interval '60"
                + " seconds',chain_last_error=? where id=?",
            e.getClass().getSimpleName(),
            b.get("id"));
        log.warn(
            "Issuer wallet binding {} deferred: {}", b.get("id"), e.getClass().getSimpleName());
      }
    }
  }

  private void attempts(CredentialProofPort c) {
    for (var a :
        db.queryForList(
            "select a.id attempt_id,a.transaction_hash,i.* from wallet_transaction_attempt a join"
                + " wallet_transaction_intent i on i.id=a.intent_id where a.status='PENDING' and"
                + " a.next_check_at<=now() order by a.next_check_at limit 50")) {
      UUID attempt = id(a, "attempt_id");
      String hash = (String) a.get("transaction_hash");
      try {
        check(
            ((Number) a.get("chain_id")).longValue() == c.chainId()
                && c.contractAddress().equals(a.get("contract_address")),
            "REGISTRY_NETWORK_CHANGED");
        if (!c.transactionMatches(
            hash, (String) a.get("expected_signer"), (String) a.get("calldata"))) {
          db.update(
              "update wallet_transaction_attempt set"
                  + " last_error='TRANSACTION_NOT_VISIBLE_OR_MISMATCH',next_check_at=now()+interval"
                  + " '30 seconds' where id=?",
              attempt);
          continue;
        }
        if (c.reverted(hash)) {
          db.update(
              "update wallet_transaction_attempt set"
                  + " status='REVERTED',last_error='TRANSACTION_REVERTED',checked_at=now() where"
                  + " id=?",
              attempt);
          continue;
        }
        if (!c.confirmed(hash)) {
          db.update(
              "update wallet_transaction_attempt set last_error=case when created_at<now()-interval"
                  + " '15 minutes' then 'PENDING_OR_DROPPED_REPLACE_IN_WALLET_OR_PREPARE_AGAIN'"
                  + " else null end,next_check_at=now()+interval '30 seconds' where id=?",
              attempt);
          continue;
        }
        if (a.get("binding_id") != null) {
          var b =
              db.queryForMap(
                  "select * from organization_wallet_binding where id=?", a.get("binding_id"));
          String signer = c.signer(hash(id(b, "organization_id").toString()));
          if (!signer.equals(b.get("wallet_address"))) {
            tx.executeWithoutResult(
                t -> {
                  db.update(
                      "update organization_wallet_binding set"
                          + " status='SUPERSEDED',chain_last_error='CONFIRMED_BUT_CURRENT_SIGNER_CHANGED'"
                          + " where id=? and status='AUTHORIZING'",
                      b.get("id"));
                  confirmedAttempt(a, attempt);
                });
            continue;
          }
          tx.executeWithoutResult(
              t -> {
                db.queryForMap(
                    "select id from organization where id=? for update", b.get("organization_id"));
                var currentBinding =
                    db.queryForMap(
                        "select status from organization_wallet_binding where id=? for update",
                        b.get("id"));
                if (!Set.of("AUTHORIZING", "ACTIVE", "SUSPENDED")
                    .contains(currentBinding.get("status"))) {
                  confirmedAttempt(a, attempt);
                  return;
                }
                db.update(
                    "update organization_wallet_binding set status='SUPERSEDED' where"
                        + " organization_id=? and chain_id=? and contract_address=? and"
                        + " status='ACTIVE' and id<>?",
                    b.get("organization_id"),
                    c.chainId(),
                    c.contractAddress(),
                    b.get("id"));
                db.update(
                    "update organization_wallet_binding set status=?,activated_at=now() where id=?"
                        + " and status in('AUTHORIZING','ACTIVE','SUSPENDED')",
                    signer.equals("0x0000000000000000000000000000000000000000")
                        ? "SUSPENDED"
                        : "ACTIVE",
                    b.get("id"));
                confirmedAttempt(a, attempt);
              });
        } else tx.executeWithoutResult(t -> confirmedAttempt(a, attempt));
      } catch (RuntimeException e) {
        db.update(
            "update wallet_transaction_attempt set last_error=?,next_check_at=now()+interval '60"
                + " seconds' where id=?",
            e.getClass().getSimpleName(),
            attempt);
        log.warn(
            "Wallet transaction attempt {} deferred: {}", attempt, e.getClass().getSimpleName());
      }
    }
  }

  private void confirmedAttempt(Map<String, Object> a, UUID attempt) {
    db.update(
        "update wallet_transaction_attempt set status='CONFIRMED',checked_at=now(),last_error=null"
            + " where id=?",
        attempt);
    db.update("update wallet_transaction_intent set status='CONFIRMED' where id=?", a.get("id"));
  }

  private void proofs(CredentialProofPort c) {
    for (var j :
        db.queryForList(
            "select j.*,c.organization_id,c.status"
                + " certificate_status,k.credential_hash,k.expires_at from credential_proof_job j"
                + " join certificate c on c.id=j.certificate_id join certificate_credential k on"
                + " k.certificate_id=c.id where j.status<>'CONFIRMED' and j.next_attempt_at<=now()"
                + " order by j.next_attempt_at limit 50")) {
      try {
        if (j.get("chain_id") != null)
          check(
              ((Number) j.get("chain_id")).longValue() == c.chainId()
                  && c.contractAddress().equalsIgnoreCase((String) j.get("contract_address")),
              "PROOF_NETWORK_CHANGED");
        String key = hash(j.get("certificate_id").toString());
        var proof = c.read(key);
        boolean revoke = "REVOKE".equals(j.get("action"));
        long expiry =
            j.get("expires_at") == null
                ? 0
                : ((java.sql.Timestamp) j.get("expires_at")).toInstant().getEpochSecond();
        if (proof.exists()) {
          check(
              proof.hash().equals(j.get("credential_hash"))
                  && proof.issuer().equals(hash(j.get("organization_id").toString()))
                  && proof.expiresAt() == expiry,
              "PROOF_INTEGRITY_MISMATCH");
          if (!revoke || proof.revoked()) {
            String observed = null;
            var known =
                db.queryForList(
                    "select a.transaction_hash from wallet_transaction_attempt a join"
                        + " wallet_transaction_intent i on i.id=a.intent_id where i.proof_job_id=?"
                        + " and a.status='CONFIRMED' order by a.checked_at desc limit 1",
                    j.get("id"));
            if (!known.isEmpty()) observed = (String) known.getFirst().get("transaction_hash");
            if (observed == null || !c.confirmed(observed))
              observed = c.transactionFor(key, (String) j.get("action"));
            check(observed != null && c.confirmed(observed), "PROOF_CONFIRMATION_PENDING");
            db.update(
                "update credential_proof_job set"
                    + " status='CONFIRMED',transaction_hash=?,chain_id=?,contract_address=?,block_number=?,confirmed_at=now(),last_error=null"
                    + " where id=?",
                observed,
                c.chainId(),
                c.contractAddress(),
                c.blockNumber(observed),
                j.get("id"));
            continue;
          }
        }
        boolean pending =
            db.queryForObject(
                    "select count(*) from wallet_transaction_attempt a join"
                        + " wallet_transaction_intent i on i.id=a.intent_id where i.proof_job_id=?"
                        + " and a.status='PENDING' and i.expires_at>now()",
                    Integer.class,
                    j.get("id"))
                > 0;
        String state =
            !revoke && "REVOKED".equals(j.get("certificate_status")) && !pending
                ? "CANCELLED"
                : pending ? "SUBMITTED" : "AWAITING_SIGNATURE";
        db.update(
            "update credential_proof_job set status=?,next_attempt_at=now()+interval '30"
                + " seconds',last_error=case when ?='AWAITING_SIGNATURE' then"
                + " 'ORGANIZATION_WALLET_SIGNATURE_REQUIRED' else null end where id=?",
            state,
            state,
            j.get("id"));
      } catch (RuntimeException e) {
        db.update(
            "update credential_proof_job set"
                + " last_error=?,attempts=attempts+1,next_attempt_at=now()+interval '60 seconds'"
                + " where id=?",
            e.getClass().getSimpleName(),
            j.get("id"));
        log.warn(
            "Certificate proof job {} deferred: {}", j.get("id"), e.getClass().getSimpleName());
      }
    }
  }
}

package com.skillproof.backend.blockchain.application;

import static com.skillproof.backend.common.feature.FeatureSupport.*;

import com.skillproof.backend.identity.contract.IdentityAccessQuery;
import com.skillproof.backend.operations.contract.ActivityJournal;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

@Service
public class ProofOperationsService {
  private final JdbcTemplate db;
  private final IdentityAccessQuery users;
  private final ActivityJournal audit;

  public ProofOperationsService(JdbcTemplate db, IdentityAccessQuery users, ActivityJournal audit) {
    this.db = db;
    this.users = users;
    this.audit = audit;
  }

  public List<Map<String, Object>> list(UUID actor) {
    allow(users.isActiveAdmin(actor));
    return db.queryForList(
        "select"
            + " id,certificate_id,action,status,transaction_hash,chain_id,contract_address,attempts,last_error,submitted_at,confirmed_at,block_number"
            + " from credential_proof_job order by next_attempt_at limit 100");
  }

  @org.springframework.transaction.annotation.Transactional
  public void retry(UUID actor, UUID id) {
    allow(users.isActiveAdmin(actor));
    check(
        db.update(
                "update credential_proof_job set next_attempt_at=now() where id=? and"
                    + " status<>'CONFIRMED'",
                id)
            == 1,
        "PROOF_JOB_CLOSED");
    audit.record(
        actor,
        null,
        "PROOF_DELIVERY_RETRY_REQUESTED",
        id,
        "Delivery retry only; certificate lifecycle unchanged");
  }
}

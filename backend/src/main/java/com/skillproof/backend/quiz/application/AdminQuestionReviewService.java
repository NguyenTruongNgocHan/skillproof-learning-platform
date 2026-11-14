package com.skillproof.backend.quiz.application;

import static com.skillproof.backend.common.feature.FeatureSupport.*;

import com.skillproof.backend.identity.contract.IdentityAccessQuery;
import com.skillproof.backend.operations.contract.GovernanceReadAudit;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

@Service
public class AdminQuestionReviewService {
  private final JdbcTemplate db;
  private final IdentityAccessQuery users;
  private final GovernanceReadAudit audit;

  public AdminQuestionReviewService(JdbcTemplate d, IdentityAccessQuery u, GovernanceReadAudit a) {
    db = d;
    users = u;
    audit = a;
  }

  public Map<String, Object> review(UUID admin, UUID revision, String reason) {
    allow(users.isActiveAdmin(admin));
    text(reason, 1000);
    var r =
        db.queryForMap(
            "select v.*,b.organization_id from question_version v join question q on"
                + " q.id=v.question_id join question_bank b on b.id=q.bank_id where v.id=?",
            revision);
    audit.record(admin, id(r, "organization_id"), revision, reason);
    return Map.of(
        "revision",
        r,
        "metadata",
        db.queryForList("select * from question_revision_detail where revision_id=?", revision),
        "options",
        db.queryForList(
            "select id,position,body,correct from question_option where question_version_id=? order"
                + " by position",
            revision),
        "attachments",
        db.queryForList("select * from question_attachment where revision_id=?", revision));
  }
}

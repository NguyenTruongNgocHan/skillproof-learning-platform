package com.skillproof.backend.community.application;

import static com.skillproof.backend.common.feature.FeatureSupport.*;

import com.skillproof.backend.identity.contract.IdentityAccessQuery;
import com.skillproof.backend.operations.contract.ActivityJournal;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CommunityModerationService {
  private final JdbcTemplate db;
  private final IdentityAccessQuery users;
  private final ActivityJournal journal;

  public CommunityModerationService(JdbcTemplate d, IdentityAccessQuery u, ActivityJournal j) {
    db = d;
    users = u;
    journal = j;
  }

  @Transactional
  public UUID report(UUID actor, UUID content, String reason) {
    allow(users.isActiveLearner(actor));
    users.lockActiveAccount(actor);
    check(
        db.queryForObject(
                "select count(*) from community_content where id=? and status='PUBLISHED'",
                Integer.class,
                content)
            == 1,
        "CONTENT_UNAVAILABLE");
    check(
        db.queryForObject(
                "select count(*) from community_report where reporter_id=? and content_id=? and"
                    + " status='PENDING'",
                Integer.class,
                actor,
                content)
            == 0,
        "REPORT_ALREADY_PENDING");
    UUID id = UUID.randomUUID();
    db.update(
        "insert into community_report(id,content_id,reporter_id,reason) values(?,?,?,?)",
        id,
        content,
        actor,
        text(reason, 2000));
    return id;
  }

  public List<Map<String, Object>> reports(UUID admin) {
    allow(users.isActiveAdmin(admin));
    return db.queryForList(
        "select * from community_report where status='PENDING' order by created_at limit 100");
  }

  @Transactional
  public void resolve(UUID admin, UUID id, boolean remove, String reason) {
    allow(users.isActiveAdmin(admin));
    var row = db.queryForMap("select * from community_report where id=? for update", id);
    check("PENDING".equals(row.get("status")), "REPORT_CLOSED");
    text(reason, 2000);
    if (remove)
      db.update("update community_content set status='REMOVED' where id=?", row.get("content_id"));
    db.update(
        "update community_report set status='RESOLVED',moderator_id=?,resolution=? where id=?",
        admin,
        reason,
        id);
    journal.record(admin, null, "COMMUNITY_REPORT_RESOLVED", id, reason);
  }
}

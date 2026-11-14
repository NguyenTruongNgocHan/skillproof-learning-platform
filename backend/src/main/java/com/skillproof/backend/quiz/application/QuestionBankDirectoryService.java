package com.skillproof.backend.quiz.application;

import static com.skillproof.backend.common.feature.FeatureSupport.*;

import com.skillproof.backend.identity.contract.IdentityAccessQuery;
import com.skillproof.backend.organization.contract.ScopedAuthorityQuery;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

@Service
public class QuestionBankDirectoryService {
  private final JdbcTemplate db;
  private final ScopedAuthorityQuery rights;
  private final IdentityAccessQuery users;

  public QuestionBankDirectoryService(
      JdbcTemplate d, ScopedAuthorityQuery r, IdentityAccessQuery u) {
    db = d;
    rights = r;
    users = u;
  }

  public List<Map<String, Object>> banks(UUID actor, UUID org) {
    return db
        .queryForList(
            "select b.*,(select count(*) from question q where q.bank_id=b.id and not q.archived)"
                + " question_count from question_bank b where b.organization_id=? order by"
                + " b.created_at desc",
            org)
        .stream()
        .filter(b -> rights.allowed(actor, org, "BANK_VIEW", "BANK", id(b, "id")))
        .toList();
  }

  @org.springframework.transaction.annotation.Transactional
  public void description(UUID actor, UUID bank, String description) {
    var b = db.queryForMap("select * from question_bank where id=? for update", bank);
    check(description != null && description.length() <= 4000, "BANK_DESCRIPTION");
    check(!Boolean.TRUE.equals(b.get("archived")), "BANK_ARCHIVED");
    if (b.get("organization_id") == null)
      allow(users.isActiveLearner(actor) && actor.equals(b.get("created_by")));
    else rights.require(actor, id(b, "organization_id"), "QUESTION_EDIT", "BANK", bank);
    db.update(
        "update question_bank set description=?,updated_by=?,updated_at=now() where id=?",
        description,
        actor,
        bank);
  }

  public Map<String, Object> detail(UUID actor, UUID bank) {
    var b = db.queryForMap("select * from question_bank where id=?", bank);
    if (b.get("organization_id") == null)
      allow(users.isActiveLearner(actor) && actor.equals(b.get("created_by")));
    else rights.require(actor, id(b, "organization_id"), "BANK_VIEW", "BANK", bank);
    return Map.of(
        "bank",
        b,
        "questions",
        db.queryForList(
            "select q.*,a.revision_id active_revision_id,(select count(*) from question_version v"
                + " where v.question_id=q.id and exists(select 1 from question_revision_detail d where d.revision_id=v.id and d.created_by=?)) revision_count from question q left join"
                + " question_active_revision a on a.question_id=q.id where q.bank_id=? and exists(select 1 from question_version v join question_revision_detail d on d.revision_id=v.id where v.question_id=q.id and d.created_by=?) order by"
                + " q.created_at desc",
            actor, bank, actor),
        "revisions",
        db.queryForList(
            "select"
                + " v.id,v.question_id,v.version_no,v.stem,v.created_at,d.state,d.skill_id,d.difficulty,d.created_by,d.released_at"
                + " from question_version v join question q on q.id=v.question_id left join"
                + " question_revision_detail d on d.revision_id=v.id where q.bank_id=? and d.created_by=? order by"
                + " v.created_at desc",
            bank, actor));
  }
}

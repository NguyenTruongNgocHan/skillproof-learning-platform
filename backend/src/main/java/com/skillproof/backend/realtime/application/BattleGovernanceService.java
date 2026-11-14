package com.skillproof.backend.realtime.application;

import com.skillproof.backend.motivation.MotivationService;
import static com.skillproof.backend.common.feature.FeatureSupport.*;

import com.skillproof.backend.identity.contract.IdentityAccessQuery;
import com.skillproof.backend.operations.contract.*;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class BattleGovernanceService {
  private final MotivationService motivation;
  private final JdbcTemplate db;
  private final IdentityAccessQuery users;
  private final GovernanceReadAudit readAudit;
  private final ActivityJournal journal;

  public BattleGovernanceService(
      JdbcTemplate d, IdentityAccessQuery u, GovernanceReadAudit a, ActivityJournal j,
      MotivationService motivation) {
    db = d;
    users = u;
    readAudit = a;
    journal = j;
    this.motivation = motivation;
  }

  public List<Map<String, Object>> history(UUID actor, int page) {
    allow(users.isActiveLearner(actor));
    return db.queryForList(
        "select s.*,r.status result_status,r.winner_id,case when m.battle_id is not null then"
            + " 'VOID' else r.status end effective_result_status from battle_participant p join"
            + " battle_session s on s.id=p.battle_id left join battle_result r on r.battle_id=s.id"
            + " left join battle_moderation m on m.battle_id=s.id where p.learner_id=? order by"
            + " s.created_at desc limit 20 offset ?",
        actor,
        Math.max(0, page) * 20);
  }

  public List<Map<String, Object>> list(UUID admin, int page) {
    allow(users.isActiveAdmin(admin));
    return db.queryForList(
        "select s.*,r.status result_status from battle_session s left join battle_result r on"
            + " r.battle_id=s.id order by s.created_at desc limit 20 offset ?",
        Math.max(0, page) * 20);
  }

  public Map<String, Object> review(UUID admin, UUID battle, String reason) {
    allow(users.isActiveAdmin(admin));
    var state = db.queryForMap("select * from battle_session where id=?", battle);
    readAudit.record(admin, null, battle, text(reason, 1000));
    return Map.of(
        "battle",
        state,
        "participants",
        db.queryForList("select * from battle_participant where battle_id=?", battle),
        "answers",
        db.queryForList(
            "select * from battle_answer where battle_id=? order by received_at", battle),
        "result",
        db.queryForList("select * from battle_result where battle_id=?", battle),
        "moderation",
        db.queryForList("select * from battle_moderation where battle_id=?", battle),
        "ratingAdjustments",
        db.queryForList("select * from battle_rating_adjustment where battle_id=?", battle));
  }

  @Transactional
  public void invalidate(UUID admin, UUID battle, String reason) {
    allow(users.isActiveAdmin(admin));
    text(reason, 1000);
    db.queryForObject("select pg_advisory_xact_lock(924017)", Object.class);
    db.queryForMap("select * from battle_session where id=? for update", battle);
    var r = db.queryForMap("select * from battle_result where battle_id=?", battle);
    check("VALID".equals(r.get("status")), "VALID_RESULT_REQUIRED");
    if (db.queryForObject(
            "select count(*) from battle_moderation where battle_id=?", Integer.class, battle)
        > 0) return;
    var changes =
        db.queryForList(
            "select * from battle_rating_history where battle_id=? order by learner_id", battle);
    check(changes.size() == 2, "RATING_HISTORY_REQUIRED");
    for (var h : changes)
      check(
          db.queryForObject(
                  "select count(*) from battle_reservation where learner_id=? and battle_id is not"
                      + " null",
                  Integer.class,
                  h.get("learner_id"))
              == 0,
          "WAIT_FOR_ACTIVE_BATTLE");
    db.update(
        "insert into battle_moderation(battle_id,admin_id,reason) values(?,?,?)",
        battle,
        admin,
        reason);
    for (var h : changes) {
      var current =
          db.queryForMap(
              "select * from battle_rating where learner_id=? and skill_id=? and season=? for"
                  + " update",
              h.get("learner_id"),
              h.get("skill_id"),
              h.get("season"));
      int before = ((Number) current.get("rating")).intValue();
      int reversal =
          ((Number) h.get("old_rating")).intValue() - ((Number) h.get("new_rating")).intValue();
      int after = Math.max(0, before + reversal);
      db.update(
          "insert into"
              + " battle_rating_adjustment(id,battle_id,learner_id,skill_id,season,old_rating,new_rating)"
              + " values(?,?,?,?,?,?,?)",
          UUID.randomUUID(),
          battle,
          h.get("learner_id"),
          h.get("skill_id"),
          h.get("season"),
          before,
          after);
      db.update(
          "update battle_rating set rating=?,battle_count=greatest(0,battle_count-1) where"
              + " learner_id=? and skill_id=? and season=?",
          after,
          h.get("learner_id"),
          h.get("skill_id"),
          h.get("season"));
      UUID correction =
          UUID.nameUUIDFromBytes(
              (battle + ":" + h.get("learner_id") + ":MODERATION_VOID")
                  .getBytes(java.nio.charset.StandardCharsets.UTF_8));
      db.update(
          "insert into"
              + " interaction_event(id,learner_id,event_type,target_type,target_id,source_event_id,occurred_at,context)"
              + " values(?,?,'BATTLE_INVALIDATED','BATTLE',?,?,now(),jsonb_build_object('effectiveStatus','VOID','oldRating',cast(?"
              + " as integer),'newRating',cast(? as integer))) on conflict(source_event_id) do"
              + " nothing",
          correction,
          h.get("learner_id"),
          battle,
          correction,
          before,
          after);
      journal.notify(
          id(h, "learner_id"),
          null,
          "BATTLE",
          "Battle rating corrected after moderation",
          "/app/battles/" + battle);
    }
    motivation.invalidateBattle(battle);
    journal.record(admin, null, "BATTLE_INVALIDATED", battle, reason);
  }
}

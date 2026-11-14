package com.skillproof.backend.talent.application;

import static com.skillproof.backend.common.feature.FeatureSupport.*;

import com.skillproof.backend.identity.contract.IdentityAccessQuery;
import com.skillproof.backend.operations.contract.ActivityJournal;
import com.skillproof.backend.organization.contract.ScopedAuthorityQuery;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TalentService {
  private final JdbcTemplate db;
  private final IdentityAccessQuery users;
  private final ScopedAuthorityQuery rights;
  private final ActivityJournal journal;

  public TalentService(
      JdbcTemplate d, IdentityAccessQuery u, ScopedAuthorityQuery r, ActivityJournal j) {
    db = d;
    users = u;
    rights = r;
    journal = j;
  }

  @Transactional
  public void privacy(
      UUID learner,
      String visibility,
      boolean leaderboard,
      boolean contact,
      boolean learning,
      boolean certificates,
      boolean battle,
      boolean activity,
      boolean community) {
    allow(users.isActiveLearner(learner));
    check(Set.of("PRIVATE", "ORGANIZATIONS", "PUBLIC").contains(visibility), "VISIBILITY_INVALID");
    db.update(
        "insert into learner_visibility values(?,?,?,?,?,?,?,?,?,now()) on conflict(learner_id) do"
            + " update set"
            + " profile_visibility=excluded.profile_visibility,leaderboard_visible=excluded.leaderboard_visible,contactable=excluded.contactable,share_learning=excluded.share_learning,share_certificates=excluded.share_certificates,share_battle=excluded.share_battle,share_activity=excluded.share_activity,share_community=excluded.share_community,updated_at=now()",
        learner,
        visibility,
        leaderboard,
        contact,
        learning,
        certificates,
        battle,
        activity,
        community);
  }

  public List<Map<String, Object>> discover(UUID actor, UUID org, int page) {
    rights.require(actor, org, "TALENT_DISCOVER", "ORGANIZATION", null);
    return db.queryForList(
        "select u.id,u.display_name,v.contactable from user_account u join learner_visibility v on"
            + " v.learner_id=u.id where u.status='ACTIVE' and v.profile_visibility"
            + " in('PUBLIC','ORGANIZATIONS') and not exists(select 1 from learner_block b where"
            + " b.learner_id=u.id and b.organization_id=?) order by u.display_name,u.id limit 20"
            + " offset ?",
        org,
        Math.max(0, page) * 20);
  }

  public Map<String, Object> portfolio(UUID actor, UUID org, UUID learner) {
    allow(users.isActiveLearner(learner));
    if (!Objects.equals(actor, learner)) {
      var v = db.queryForMap("select * from learner_visibility where learner_id=?", learner);
      if (!"PUBLIC".equals(v.get("profile_visibility"))) {
        check("ORGANIZATIONS".equals(v.get("profile_visibility")), "PROFILE_PRIVATE");
        rights.require(actor, org, "TALENT_DISCOVER", "ORGANIZATION", null);
      } else
        allow(
            actor == null
                || users.find(actor).filter(IdentityAccessQuery.Account::active).isPresent());
      if (org != null)
        check(
            db.queryForObject(
                    "select count(*) from learner_block where learner_id=? and organization_id=?",
                    Integer.class,
                    learner,
                    org)
                == 0,
            "ORGANIZATION_BLOCKED");
    }
    var result = new LinkedHashMap<String, Object>();
    result.put(
        "learner", db.queryForMap("select id,display_name from user_account where id=?", learner));
    result.put(
        "completedCourses",
        db.queryForList(
            "select e.version_id,e.completed_at,v.published_title from enrollment e join"
                + " course_version v on v.id=e.version_id where e.learner_id=? and"
                + " e.status='COMPLETED'",
            learner));
    result.put(
        "certificates",
        db.queryForList(
            "select c.serial_number,c.program_name,c.issuer_name,c.status,c.issued_at,j.status"
                + " proof_status from certificate c join credential_proof_job j on"
                + " j.certificate_id=c.id and j.action='ISSUE' and j.status='CONFIRMED' where"
                + " c.learner_user_id=? and c.status='ISSUED' and not exists(select 1 from"
                + " certificate_credential k where k.certificate_id=c.id and k.expires_at<=now())",
            learner));
    result.put(
        "ratings",
        db.queryForList(
            "select skill_id,season,rating,battle_count from battle_rating where learner_id=?",
            learner));
    result.put(
        "activity30Days",
        db.queryForMap(
            "select count(distinct (occurred_at at time zone 'UTC')::date)"
                + " active_learning_days,count(*) learning_events from learning_signal where"
                + " learner_id=? and occurred_at>=now()-interval '30 days'",
            learner));
    result.put(
        "communityContributions",
        db.queryForObject(
            "select count(*) from community_content where creator_id=? and status='PUBLISHED'",
            Integer.class,
            learner));
    if (!Objects.equals(actor, learner)) {
      var v = db.queryForMap("select * from learner_visibility where learner_id=?", learner);
      if (!Boolean.TRUE.equals(v.get("share_learning"))) result.remove("completedCourses");
      if (!Boolean.TRUE.equals(v.get("share_certificates"))) result.remove("certificates");
      if (!Boolean.TRUE.equals(v.get("share_battle"))) result.remove("ratings");
      if (!Boolean.TRUE.equals(v.get("share_activity"))) result.remove("activity30Days");
      if (!Boolean.TRUE.equals(v.get("share_community"))) result.remove("communityContributions");
    }
    return result;
  }

  @Transactional
  public UUID invite(UUID actor, UUID org, UUID learner, String message) {
    rights.require(actor, org, "TALENT_CONTACT", "ORGANIZATION", null);
    users.lockActiveAccount(actor);
    check(users.isActiveLearner(learner) && !actor.equals(learner), "INVALID_CONTACT");
    check(
        db.queryForObject(
                "select count(*) from learner_visibility where learner_id=? and contactable and"
                    + " profile_visibility<>'PRIVATE'",
                Integer.class,
                learner)
            == 1,
        "CONTACT_DISABLED");
    check(
        db.queryForObject(
                "select count(*) from learner_block where learner_id=? and organization_id=?",
                Integer.class,
                learner,
                org)
            == 0,
        "ORGANIZATION_BLOCKED");
    check(
        db.queryForObject(
                "select count(*) from talent_connection where organizer_id=? and"
                    + " created_at>=now()-interval '1 day'",
                Integer.class,
                actor)
            < 20,
        "CONTACT_RATE_LIMIT");
    check(
        db.queryForObject(
                "select count(*) from talent_connection where organization_id=? and learner_id=?"
                    + " and created_at>=now()-interval '7 days'",
                Integer.class,
                org,
                learner)
            == 0,
        "CONTACT_COOLDOWN");
    UUID id = UUID.randomUUID();
    db.update(
        "insert into talent_connection(id,organization_id,organizer_id,learner_id,message)"
            + " values(?,?,?,?,?)",
        id,
        org,
        actor,
        learner,
        text(message, 2000));
    journal.notify(
        learner,
        org,
        "CONNECTION",
        "Organization sent a connection invitation",
        "/app/connections");
    journal.record(actor, org, "TALENT_CONTACT_REQUESTED", learner, "Learner opted in");
    return id;
  }

  @Transactional
  public void decide(UUID learner, UUID invitation, boolean accept) {
    allow(users.isActiveLearner(learner));
    var i = db.queryForMap("select * from talent_connection where id=? for update", invitation);
    allow(learner.equals(i.get("learner_id")));
    check("PENDING".equals(i.get("status")), "CONNECTION_CLOSED");
    if (accept)
      check(
          db.queryForObject(
                  "select count(*) from learner_block where learner_id=? and organization_id=?",
                  Integer.class,
                  learner,
                  i.get("organization_id"))
              == 0,
          "ORGANIZATION_BLOCKED");
    db.update(
        "update talent_connection set status=?,decided_at=now() where id=?",
        accept ? "ACCEPTED" : "DECLINED",
        invitation);
  }

  @Transactional
  public void revokeConsent(UUID learner, UUID invitation) {
    allow(users.isActiveLearner(learner));
    check(
        db.update(
                "update talent_connection set status='REVOKED',decided_at=now() where id=? and"
                    + " learner_id=? and status in('PENDING','ACCEPTED')",
                invitation,
                learner)
            == 1,
        "CONNECTION_NOT_FOUND");
  }

  public List<Map<String, Object>> inbox(UUID learner) {
    allow(users.isActiveLearner(learner));
    return db.queryForList(
        "select * from talent_connection where learner_id=? order by created_at desc limit 100",
        learner);
  }

  public Map<String, Object> contact(UUID actor, UUID invitation) {
    var i = db.queryForMap("select * from talent_connection where id=?", invitation);
    rights.require(actor, id(i, "organization_id"), "TALENT_CONTACT", "ORGANIZATION", null);
    check("ACCEPTED".equals(i.get("status")), "CONSENT_REQUIRED");
    check(
        db.queryForObject(
                "select count(*) from learner_visibility where learner_id=? and contactable",
                Integer.class,
                i.get("learner_id"))
            == 1,
        "CONSENT_WITHDRAWN");
    check(
        db.queryForObject(
                "select count(*) from learner_block where learner_id=? and organization_id=?",
                Integer.class,
                i.get("learner_id"),
                i.get("organization_id"))
            == 0,
        "ORGANIZATION_BLOCKED");
    journal.record(
        actor,
        id(i, "organization_id"),
        "LEARNER_EMAIL_VIEWED",
        id(i, "learner_id"),
        invitation.toString());
    return Map.of(
        "email",
        users
            .find(id(i, "learner_id"))
            .filter(IdentityAccessQuery.Account::active)
            .orElseThrow()
            .email());
  }

  @Transactional
  public void block(UUID learner, UUID org) {
    allow(users.isActiveLearner(learner));
    db.update("insert into learner_block values(?,?) on conflict do nothing", learner, org);
    db.update(
        "update talent_connection set status='REVOKED',decided_at=now() where learner_id=? and"
            + " organization_id=? and status in('PENDING','ACCEPTED')",
        learner,
        org);
  }

  public List<Map<String, Object>> leaderboard(UUID skill, String season, int page) {
    return db.queryForList(
        "select r.learner_id,u.display_name,r.rating,r.battle_count,case when r.battle_count>=5"
            + " then rank() over(partition by (r.battle_count>=5) order by r.rating desc) else null"
            + " end standing,(r.battle_count<5) provisional from battle_rating r join"
            + " learner_visibility v on v.learner_id=r.learner_id and v.leaderboard_visible join"
            + " user_account u on u.id=r.learner_id and u.status='ACTIVE' where r.skill_id=? and"
            + " r.season=? order by r.rating desc,r.battle_count desc,r.learner_id limit 20 offset"
            + " ?",
        skill,
        season,
        Math.max(0, page) * 20);
  }
}

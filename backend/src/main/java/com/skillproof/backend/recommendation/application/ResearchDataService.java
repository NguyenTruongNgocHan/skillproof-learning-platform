package com.skillproof.backend.recommendation.application;

import static com.skillproof.backend.common.feature.FeatureSupport.*;

import com.skillproof.backend.identity.contract.IdentityAccessQuery;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ResearchDataService {
  private final JdbcTemplate db;
  private final IdentityAccessQuery users;

  public ResearchDataService(JdbcTemplate d, IdentityAccessQuery u) {
    db = d;
    users = u;
  }

  @Transactional
  public UUID goal(UUID learner, UUID skill, int level) {
    allow(users.isActiveLearner(learner));
    check(level >= 1 && level <= 5, "TARGET_LEVEL");
    UUID id = UUID.randomUUID();
    db.update(
        "insert into learning_goal(id,learner_id,skill_id,target_level) values(?,?,?,?)",
        id,
        learner,
        skill,
        level);
    return id;
  }

  /** Idempotent projection from authoritative records, never trusts client achievement. */
  @Scheduled(fixedDelay = 15000)
  @Transactional
  public void collect() {
    db.update(
        "insert into"
            + " interaction_event(id,learner_id,event_type,target_type,target_id,revision_id,source_event_id,occurred_at,context)"
            + " select s.id,s.learner_id,case s.kind when 'ENROLLED' then 'PATH_ENROLLED' when"
            + " 'ASSESSMENT_FINALIZED' then 'ASSESSMENT_COMPLETED' else 'RESOURCE_COMPLETED'"
            + " end,case s.kind when 'ENROLLED' then 'COURSE_VERSION' when 'ASSESSMENT_FINALIZED'"
            + " then 'ASSESSMENT_ATTEMPT' else 'RESOURCE' end,case s.kind when 'ENROLLED' then"
            + " s.course_version_id else s.reference_id"
            + " end,s.course_version_id,s.id,s.occurred_at,jsonb_strip_nulls(jsonb_build_object('courseVersionId',s.course_version_id,'scorePercent',s.details->'scorePercent','passed',s.details->'passed'))"
            + " from learning_signal s where s.kind"
            + " in('ENROLLED','RESOURCE_COMPLETED','ASSESSMENT_FINALIZED') on"
            + " conflict(source_event_id) do nothing");
    db.update(
        "insert into"
            + " interaction_event(id,learner_id,event_type,target_type,target_id,revision_id,source_event_id,occurred_at,context)"
            + " select"
            + " a.id,a.learner_id,'QUIZ_ATTEMPTED','COMMUNITY_CONTENT',r.content_id,r.id,a.id,a.finished_at,jsonb_build_object('scorePercent',a.score_percent,'skillId',r.skill_id)"
            + " from community_attempt a join community_revision r on r.id=a.revision_id where"
            + " a.finished_at is not null on conflict(source_event_id) do nothing");
    db.update(
        "insert into"
            + " interaction_event(id,learner_id,event_type,target_type,target_id,source_event_id,occurred_at,context)"
            + " select"
            + " md5(h.battle_id::text||h.learner_id::text)::uuid,h.learner_id,'BATTLE_COMPLETED','BATTLE',h.battle_id,md5(h.battle_id::text||h.learner_id::text)::uuid,r.finalized_at,jsonb_build_object('skillId',h.skill_id,'outcome',case"
            + " when r.winner_id is null then 'DRAW' when r.winner_id=h.learner_id then 'WIN' else"
            + " 'LOSS' end) from battle_rating_history h join battle_result r on"
            + " r.battle_id=h.battle_id where r.status='VALID' on conflict(source_event_id) do"
            + " nothing");
    db.update(
        "insert into"
            + " interaction_event(id,learner_id,event_type,target_type,target_id,source_event_id,occurred_at,context)"
            + " select"
            + " e.id,e.learner_id,'CONTENT_RATED','COMMUNITY_CONTENT',e.content_id,e.id,e.occurred_at,jsonb_build_object('rating',e.rating)"
            + " from community_rating_event e on conflict(source_event_id) do nothing");
  }

  @Transactional
  public void viewed(UUID learner, UUID content, UUID action) {
    allow(users.isActiveLearner(learner));
    users.lockActiveAccount(learner);
    check(action != null, "ACTION_ID_REQUIRED");
    var r =
        db.queryForMap(
            "select r.id from community_revision r join community_content c on c.id=r.content_id"
                + " where c.id=? and c.status='PUBLISHED' and r.published_at is not null order by"
                + " r.revision_no desc limit 1",
            content);
    check(
        db.queryForObject(
                "select count(*) from interaction_event where learner_id=? and"
                    + " event_type='CONTENT_VIEWED' and recorded_at>=now()-interval '1 minute'",
                Integer.class,
                learner)
            < 60,
        "VIEW_RATE_LIMIT");
    UUID key =
        UUID.nameUUIDFromBytes(
            (learner + ":view:" + content + ":" + action)
                .getBytes(java.nio.charset.StandardCharsets.UTF_8));
    db.update(
        "insert into"
            + " interaction_event(id,learner_id,event_type,target_type,target_id,revision_id,source_event_id,occurred_at)"
            + " values(?,?,'CONTENT_VIEWED','COMMUNITY_CONTENT',?,?,?,now()) on"
            + " conflict(source_event_id) do nothing",
        key,
        learner,
        content,
        r.get("id"),
        key);
  }

  @Transactional
  public Map<String, Object> recommend(UUID learner) {
    allow(users.isActiveLearner(learner));
    UUID run = UUID.randomUUID();
    db.update(
        "insert into recommendation_run(id,learner_id,model_key,model_version,feature_version)"
            + " values(?,?,'M0_CONTENT_BASED','goal-overlap-v1','rec-feature-v1')",
        run,
        learner);
    var rows =
        db.queryForList(
            "select r.id revision_id,c.title,r.description,r.skill_id,r.difficulty,r.price_vnd,case"
                + " when exists(select 1 from learning_goal g where g.learner_id=? and"
                + " g.skill_id=r.skill_id) then 1.0 else 0.0 end score from community_revision r"
                + " join community_content c on c.id=r.content_id where c.status='PUBLISHED' and"
                + " r.published_at is not null and not exists(select 1 from community_revision"
                + " newer where newer.content_id=c.id and newer.published_at is not null and"
                + " newer.revision_no>r.revision_no) order by score desc,r.published_at desc,r.id"
                + " limit 20",
            learner);
    int rank = 0;
    for (var row : rows) {
      UUID item = UUID.randomUUID();
      db.update(
          "insert into recommendation_item values(?,?,?,?,?)",
          item,
          run,
          row.get("revision_id"),
          ++rank,
          row.get("score"));
      row.put("itemId", item);
      row.put("rank", rank);
    }
    return Map.of(
        "runId",
        run,
        "model",
        "M0_CONTENT_BASED",
        "modelVersion",
        "goal-overlap-v1",
        "items",
        rows);
  }

  @Transactional
  public void response(UUID learner, UUID item, String type, UUID action) {
    allow(users.isActiveLearner(learner));
    check(
        Set.of("RECOMMENDATION_IMPRESSION", "RECOMMENDATION_SELECTED").contains(type),
        "EVENT_TYPE");
    var row =
        db.queryForMap(
            "select r.learner_id,i.revision_id from recommendation_item i join recommendation_run r"
                + " on r.id=i.run_id join community_revision v on v.id=i.revision_id join"
                + " community_content c on c.id=v.content_id where i.id=? and c.status='PUBLISHED'",
            item);
    allow(learner.equals(row.get("learner_id")));
    UUID key =
        UUID.nameUUIDFromBytes(
            (learner + ":" + item + ":" + type + ":" + action)
                .getBytes(java.nio.charset.StandardCharsets.UTF_8));
    db.update(
        "insert into"
            + " interaction_event(id,learner_id,event_type,target_type,target_id,revision_id,source_event_id,occurred_at)"
            + " values(?,?,?,'RECOMMENDATION_ITEM',?,?,?,now()) on conflict(source_event_id) do"
            + " nothing",
        key,
        learner,
        type,
        item,
        row.get("revision_id"),
        key);
  }

  @Transactional(
      readOnly = true,
      isolation = org.springframework.transaction.annotation.Isolation.REPEATABLE_READ)
  public Map<String, Object> export(UUID actor, java.time.Instant cutoff, int page) {
    allow(users.isActiveAdmin(actor));
    check(
        cutoff != null && !cutoff.isAfter(java.time.Instant.now()) && page >= 0, "CUTOFF_INVALID");
    var at = java.sql.Timestamp.from(cutoff);
    long total =
        db.queryForObject(
            "select count(*) from interaction_event where occurred_at<=? and recorded_at<=?",
            Long.class,
            at,
            at);
    var events =
        db.queryForList(
            "select"
                + " id,learner_id,event_type,target_type,target_id,revision_id,occurred_at,recorded_at,origin,context::text"
                + " context_json from interaction_event where occurred_at<=? and recorded_at<=?"
                + " order by occurred_at,id limit 1000 offset ?",
            at,
            at,
            (long) page * 1000);
    var contents =
        db.queryForList(
            "select r.id,r.content_id,c.title,r.description,r.skill_id,r.difficulty,r.published_at"
                + " from community_revision r join community_content c on c.id=r.content_id where"
                + " r.published_at<=? and (select h.status from community_visibility_event h where"
                + " h.content_id=c.id and h.occurred_at<=? order by h.occurred_at desc,h.id desc"
                + " limit 1)='PUBLISHED' and not exists(select 1 from community_revision newer"
                + " where newer.content_id=c.id and newer.published_at<=? and"
                + " newer.revision_no>r.revision_no) order by r.id",
            at,
            at,
            at);
    var out = new LinkedHashMap<String, Object>();
    out.put("eventSchemaVersion", 1);
    out.put("featureSchemaVersion", "rec-feature-v1");
    out.put("candidatePolicyVersion", "published-at-cutoff-v1");
    out.put("cutoff", cutoff);
    out.put("cutoffPolicy", "OCCURRED_AND_RECORDED_AT_OR_BEFORE_CUTOFF");
    out.put("battleCorrectionPolicy", "MATCH_BY_LEARNER_AND_TARGET_ID");
    out.put("battleCorrectionEventType", "BATTLE_INVALIDATED");
    out.put("page", page);
    out.put("pageSize", 1000);
    out.put("totalEvents", total);
    out.put("hasMore", ((long) page + 1) * 1000 < total);
    out.put("events", events);
    out.put("contents", contents);
    out.put("evaluationReady", false);
    return out;
  }
}

package com.skillproof.backend.discovery.infrastructure;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.skillproof.backend.discovery.domain.RecommendationRanker;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/** Persistence and deterministic ranking for course and shared-resource discovery. */
@Repository
public class DiscoveryJdbcRepository {
  private static final String MODEL_VERSION = "hybrid-content-coenrollment-popularity-v2";
  private final JdbcTemplate db;
  private final ObjectMapper json;

  public DiscoveryJdbcRepository(JdbcTemplate db, ObjectMapper json) {
    this.db = db;
    this.json = json;
  }

  @Transactional
  public UUID createRecommendationRun(UUID userId, int limit, String queryText) {
    String query = queryText == null ? "" : queryText.trim();
    boolean profilePersonalizationEnabled = profilePersonalizationEnabled(userId);
    List<Map<String, Object>> candidates = courseCandidates(userId, query, profilePersonalizationEnabled);
    candidates.addAll(resourceCandidates(query));
    RecommendationRanker.rank(candidates, !query.isBlank() || (profilePersonalizationEnabled && hasPersonalizationSignals(userId)), MODEL_VERSION);
    if (candidates.size() > limit) {
      candidates = new ArrayList<>(candidates.subList(0, limit));
    }

    String snapshotHash = snapshotHash(userId, query, candidates);
    UUID runId = db.queryForObject(
        "insert into recommendation_run(user_id,model_version,input_snapshot_hash,expires_at) "
            + "values(?,?,?,now()+interval '30 days') returning id",
        UUID.class, userId, MODEL_VERSION, snapshotHash);
    int position = 1;
    for (Map<String, Object> item : candidates) {
      db.update("""
          insert into recommendation_item(run_id, position, course_id, course_version_id,
            library_resource_id, score, explanation)
          values (?, ?, ?, ?, ?, ?, ?::jsonb)
        """, runId, position++, item.get("course_id"), item.get("course_version_id"),
          item.get("resource_id"), item.get("score"), writeJson(item.get("explanation")));
    }
    return runId;
  }

  /** Build an ACL-filtered request snapshot; only public, version-pinned candidates leave this repository. */
  public Map<String,Object> recommendationRequest(UUID userId,String queryText,int limit) {
    String query=queryText==null?"":queryText.trim();
    boolean personalized=profilePersonalizationEnabled(userId);
    List<Map<String,Object>> rows=courseCandidates(userId,query,personalized);
    rows.addAll(resourceCandidates(query));
    List<Map<String,Object>> candidates=new ArrayList<>();
    Map<String,Map<String,Object>> byId=new LinkedHashMap<>();
    for(Map<String,Object> row:rows) {
      Object version=row.get("course_version_id"),resource=row.get("resource_id");
      String id=String.valueOf(version==null?resource:version);
      List<String> skills=stringArray(row.get("skills"));
      Map<String,Object> candidate=new LinkedHashMap<>();
      candidate.put("id",id);candidate.put("target_type",version==null?"LIBRARY_RESOURCE":"COURSE");
      candidate.put("title",row.get("title"));candidate.put("summary",row.get("summary")==null?"":row.get("summary"));
      candidate.put("skills",skills);candidate.put("difficulty",null);candidate.put("prerequisites",List.of());
      candidate.put("popularity",number(row.get("popularity_score")));
      candidate.put("collaborative_score",number(row.get("collab_score")));
      candidates.add(candidate);byId.put(id,row);
    }
    List<String> interests=db.queryForList("select label from learner_interest where user_id=? order by label limit 100",String.class,userId);
    Map<String,Double> skillLevels=new LinkedHashMap<>();
    for(Map<String,Object> skill:db.queryForList("select s.name,ts.proficiency from talent_profile p join talent_skill ts on ts.profile_id=p.id join skill s on s.id=ts.skill_id where p.user_id=?",userId)) {
      String level=String.valueOf(skill.get("proficiency")).toUpperCase(java.util.Locale.ROOT);
      double normalized=switch(level){case "BEGINNER"->0.2;case "INTERMEDIATE"->0.5;case "ADVANCED"->0.75;case "EXPERT"->1.0;default->0.0;};
      skillLevels.put(String.valueOf(skill.get("name")),normalized);
    }
    String goal=db.query("select title from learner_learning_goal where user_id=? and status='ACTIVE' order by is_primary desc,created_at desc limit 1",rs->rs.next()?rs.getString(1):"",userId);
    List<String> completed=db.queryForList("select distinct course_version_id::text from enrollment where learner_id=? and status='COMPLETED'",String.class,userId);
    List<String> active=db.queryForList("select distinct course_version_id::text from enrollment where learner_id=? and status in('ACTIVE','SUSPENDED')",String.class,userId);
    Map<String,Object> payload=new LinkedHashMap<>();payload.put("learner_id",userId.toString());payload.put("query",query);
    payload.put("learning_goal",goal==null?"":goal);payload.put("interests",interests);payload.put("skill_levels",skillLevels);
    payload.put("completed_ids",completed);payload.put("active_ids",active);payload.put("candidates",candidates);
    payload.put("limit",Math.max(1,Math.min(limit,30)));
    // Keep the allowed-source mapping request-local for the service to verify and persist.
    payload.put("_candidate_rows",byId);
    return payload;
  }

  @Transactional
  public UUID persistAiRecommendations(UUID userId,Map<String,Object> payload,Map<String,Object> result) {
    Object raw=result.get("items");
    if(!(raw instanceof List<?> items))throw new IllegalArgumentException("AI recommendation response must contain an items array");
    @SuppressWarnings("unchecked") Map<String,Map<String,Object>> candidates=(Map<String,Map<String,Object>>)payload.get("_candidate_rows");
    List<Map<String,Object>> selected=new ArrayList<>();
    java.util.HashSet<String> seen=new java.util.HashSet<>();
    for(Object item:items) {
      if(!(item instanceof Map<?,?> map))continue;
      String id=String.valueOf(map.get("id"));
      if(!candidates.containsKey(id)||!seen.add(id))continue;
      Map<String,Object> ranked=new LinkedHashMap<>();
      ranked.put("candidate",candidates.get(id));ranked.put("id",id);
      ranked.put("position",selected.size()+1);ranked.put("score",number(map.get("score")));
      ranked.put("reasons",map.get("reasons"));ranked.put("signal_scores",map.get("signal_scores"));
      ranked.put("target_type",map.get("target_type"));selected.add(ranked);
    }
    String model=String.valueOf(result.getOrDefault("model_version","skillproof-ai-unknown"));
    String snapshotHash=snapshotHash(userId,String.valueOf(payload.getOrDefault("query","")),selected);
    UUID run=db.queryForObject("insert into recommendation_run(user_id,model_version,input_snapshot_hash,expires_at) values(?,?,?,now()+interval '30 days') returning id",UUID.class,userId,model,snapshotHash);
    int position=1;
    for(Map<String,Object> item:selected) {
      @SuppressWarnings("unchecked") Map<String,Object> candidate=(Map<String,Object>)item.get("candidate");
      Object explanation=Map.of("reasons",item.get("reasons")==null?List.of():item.get("reasons"),"signalScores",item.get("signal_scores")==null?Map.of():item.get("signal_scores"),"modelVersion",model);
      db.update("insert into recommendation_item(run_id,position,course_id,course_version_id,library_resource_id,score,explanation) values(?,?,?,?,?,?,?::jsonb)",
          run,position++,candidate.get("course_id"),candidate.get("course_version_id"),candidate.get("resource_id"),item.get("score"),writeJson(explanation));
    }
    return run;
  }

  private List<String> stringArray(Object raw) {
    if(raw instanceof java.sql.Array array)try{Object values=array.getArray();if(values instanceof Object[] items)return java.util.Arrays.stream(items).map(String::valueOf).toList();}catch(java.sql.SQLException ignored){}
    if(raw instanceof Object[] items)return java.util.Arrays.stream(items).map(String::valueOf).toList();
    if(raw instanceof List<?> items)return items.stream().map(String::valueOf).toList();
    return List.of();
  }

  public List<Map<String, Object>> recommendations(UUID runId, UUID userId) {
    return db.queryForList("""
        select ri.position, ri.course_id, ri.course_version_id, ri.library_resource_id,
          ri.score, ri.explanation,
          coalesce(cv.title, lr.title) title,
          coalesce(cv.summary, lr.description) summary,
          case when ri.course_id is not null then 'COURSE' else 'LIBRARY_RESOURCE' end target_type
        from recommendation_run rr
        join recommendation_item ri on ri.run_id = rr.id
        left join course_version cv on cv.id = ri.course_version_id
        left join library_resource lr on lr.id = ri.library_resource_id
        where rr.id = ? and rr.user_id = ?
          and (rr.expires_at is null or rr.expires_at > now())
        order by ri.position
        """, runId, userId);
  }

  public boolean publishedTarget(String kind, UUID id) {
    if ("COURSE".equals(kind)) {
      return Boolean.TRUE.equals(db.queryForObject(
          "select exists(select 1 from course c join course_version v on v.course_id=c.id "
              + "where c.id=? and c.status='PUBLISHED' and v.status='PUBLISHED')",
          Boolean.class, id));
    }
    if ("LIBRARY_RESOURCE".equals(kind)) {
      return Boolean.TRUE.equals(db.queryForObject(
          "select exists(select 1 from library_resource where id=? and status='PUBLISHED' "
              + "and visibility='PUBLIC')", Boolean.class, id));
    }
    return false;
  }

  public UUID interaction(UUID userId, String kind, UUID targetId, String type) {
    if ("COURSE".equals(kind)) {
      return db.queryForObject("insert into discovery_interaction(user_id,course_id,interaction_type) "
          + "values(?,?,?) returning id", UUID.class, userId, targetId, type);
    }
    return db.queryForObject("insert into discovery_interaction(user_id,library_resource_id,interaction_type) "
        + "values(?,?,?) returning id", UUID.class, userId, targetId, type);
  }

  private List<Map<String, Object>> courseCandidates(UUID userId, String query, boolean profilePersonalizationEnabled) {
    return db.queryForList("""
        with latest as (
          select distinct on (v.course_id) v.id version_id, v.course_id, v.title, v.summary,
            v.description, v.published_at
          from course_version v where v.status='PUBLISHED'
          order by v.course_id, v.version_no desc
        )
        select c.id course_id, l.version_id course_version_id, null::uuid resource_id,
          l.title, l.summary,
          coalesce((select array_agg(s.name order by s.name) from course_version_skill cvs join skill s on s.id=cvs.skill_id where cvs.course_version_id=l.version_id),ARRAY[]::text[]) skills,
          (case when ? <> '' and (
             lower(l.title) like '%'||lower(?)||'%' or lower(coalesce(l.summary,'')) like '%'||lower(?)||'%'
             or lower(coalesce(l.description,'')) like '%'||lower(?)||'%'
             or exists(select 1 from course_version_skill cvs join skill s on s.id=cvs.skill_id
               where cvs.course_version_id=l.version_id and
               (lower(s.name) like '%'||lower(?)||'%' or lower(s.code) like '%'||lower(?)||'%'))
           ) then 1.0 else 0.0 end
           + case when ? then coalesce((select sum(cvs.weight) from course_version_skill cvs
             join talent_profile tp on tp.user_id=? join talent_skill ts on ts.profile_id=tp.id
             where cvs.course_version_id=l.version_id and cvs.skill_id=ts.skill_id),0) else 0 end
           + case when ? then coalesce((select count(*)*0.25 from learner_interest i where i.user_id=?
             and (lower(l.title) like '%'||lower(i.label)||'%' or lower(coalesce(l.summary,'')) like '%'||lower(i.label)||'%'
               or exists(select 1 from course_version_skill cvs join skill s on s.id=cvs.skill_id
                 where cvs.course_version_id=l.version_id and (lower(s.name) like '%'||lower(i.label)||'%' or lower(s.code) like '%'||lower(i.label)||'%')))),0) else 0 end
          )::double precision content_score,
          (case when ? then (select count(*)::double precision from enrollment target
             where target.course_id=c.id and target.status='COMPLETED' and target.learner_id<>?
               and exists(select 1 from enrollment shared where shared.learner_id=target.learner_id
                 and shared.status='COMPLETED' and shared.course_id in
                   (select mine.course_id from enrollment mine where mine.learner_id=? and mine.status='COMPLETED')
                 and shared.course_id<>c.id) else 0 end) collab_score,
          (select ln(1+count(*) filter(where d.interaction_type='VIEW')
                     + 2*count(*) filter(where d.interaction_type in ('SAVE','SHARE')))
             from discovery_interaction d where d.course_id=c.id
               and d.occurred_at>now()-interval '180 days') popularity_score
        from course c join latest l on l.course_id=c.id
        where c.status='PUBLISHED'
          and not exists(select 1 from enrollment e where e.course_id=c.id and e.learner_id=?
            and e.status in('ACTIVE','COMPLETED'))
        """, query, query, query, query, query, query,
        profilePersonalizationEnabled, userId,
        profilePersonalizationEnabled, userId,
        profilePersonalizationEnabled, userId, userId, userId);
  }

  private List<Map<String, Object>> resourceCandidates(String query) {
    return db.queryForList("""
        select null::uuid course_id, null::uuid course_version_id, r.id resource_id,
          r.title, r.description summary, ARRAY[]::text[] skills,
          (case when ?<>'' and (lower(r.title) like '%'||lower(?)||'%' or lower(coalesce(r.description,'')) like '%'||lower(?)||'%') then 1.0 else 0.0 end)::double precision content_score,
          0::double precision collab_score,
          (select ln(1+count(*) filter(where d.interaction_type='VIEW')
                     + 2*count(*) filter(where d.interaction_type in ('SAVE','SHARE')))
             from discovery_interaction d where d.library_resource_id=r.id
               and d.occurred_at>now()-interval '180 days') popularity_score
        from library_resource r
        where r.status='PUBLISHED' and r.visibility='PUBLIC' and r.resource_type<>'COURSE'
          and (?='' or lower(r.title) like '%'||lower(?)||'%' or lower(coalesce(r.description,'')) like '%'||lower(?)||'%')
        """, query, query, query, query);
  }

  private boolean hasPersonalizationSignals(UUID userId) {
    return Boolean.TRUE.equals(db.queryForObject("""
        select exists(select 1 from learner_interest where user_id=?)
          or exists(select 1 from talent_skill ts join talent_profile tp on tp.id=ts.profile_id where tp.user_id=?)
          or exists(select 1 from enrollment where learner_id=? and status='COMPLETED')
        """, Boolean.class, userId, userId, userId));
  }

  private boolean profilePersonalizationEnabled(UUID userId) {
    return Boolean.TRUE.equals(db.queryForObject(
        "select coalesce((select personalization_enabled from learner_preferences where user_id=?), false)",
        Boolean.class, userId));
  }

  private double number(Object value) {
    return value instanceof Number number ? number.doubleValue() : 0;
  }

  private String snapshotHash(UUID userId, String query, List<Map<String, Object>> candidates) {
    StringBuilder snapshot = new StringBuilder(userId.toString()).append('|').append(query.toLowerCase());
    for (Map<String, Object> item : candidates) {
      snapshot.append('|').append(item.get("course_version_id")).append(':').append(item.get("resource_id"))
          .append(':').append(item.get("score"));
    }
    try {
      return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
          .digest(snapshot.toString().getBytes(StandardCharsets.UTF_8)));
    } catch (Exception ex) {
      throw new IllegalStateException("SHA-256 is unavailable", ex);
    }
  }

  private String writeJson(Object value) {
    try {
      return json.writeValueAsString(value);
    } catch (JsonProcessingException ex) {
      throw new IllegalStateException("Could not serialize recommendation explanation", ex);
    }
  }
}

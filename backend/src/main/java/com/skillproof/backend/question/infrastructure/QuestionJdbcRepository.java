package com.skillproof.backend.question.infrastructure;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.skillproof.backend.common.domain.BusinessException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/** PostgreSQL persistence for the platform-wide, versioned question bank. */
@Repository
public class QuestionJdbcRepository {
  private final JdbcTemplate jdbc;
  private final ObjectMapper mapper;

  public QuestionJdbcRepository(JdbcTemplate jdbc, ObjectMapper mapper) {
    this.jdbc = jdbc;
    this.mapper = mapper;
  }

  public UUID courseForQuiz(UUID quizId) {
    return jdbc.queryForObject("""
        select cv.course_id
          from lesson_quiz q
          join course_lesson l on l.id=q.lesson_id
          join course_module m on m.id=l.module_id
          join course_version cv on cv.id=m.course_version_id
         where q.id=?
        """, UUID.class, quizId);
  }

  public boolean communityAuthor(UUID contentId, UUID userId) {
    return Boolean.TRUE.equals(jdbc.queryForObject(
        "select exists(select 1 from community_content where id=? and author_user_id=?)",
        Boolean.class, contentId, userId));
  }

  public boolean libraryAuthor(UUID resourceId, UUID userId) {
    return Boolean.TRUE.equals(jdbc.queryForObject(
        "select exists(select 1 from library_resource where id=? and created_by_user_id=?)",
        Boolean.class, resourceId, userId));
  }

  public boolean activeSkill(UUID skillId) {
    return Boolean.TRUE.equals(jdbc.queryForObject(
        "select exists(select 1 from skill where id=? and active)", Boolean.class, skillId));
  }

  public UUID createContribution(UUID userId, String sourceType, UUID sourceId, UUID targetQuestionId,
      String visibility,
      String stem, String explanation, String difficulty, List<Map<String, Object>> options,
      List<UUID> skillIds) {
    UUID contributionId = jdbc.queryForObject("""
        insert into question_contribution(contributor_user_id,source_type,source_id,requested_visibility)
        values(?,?,?,?) returning id
        """, UUID.class, userId, sourceType, sourceId, visibility);
    String serializedOptions = json(options);
    UUID itemId = jdbc.queryForObject("""
        insert into question_contribution_item(
          contribution_id,target_question_id,proposed_stem,proposed_explanation,difficulty,proposed_options)
        values(?,?,?,?,?,cast(? as jsonb)) returning id
        """, UUID.class, contributionId, targetQuestionId, stem, explanation, difficulty, serializedOptions);
    for (UUID skillId : skillIds) {
      jdbc.update("insert into question_contribution_skill(contribution_item_id,skill_id) values(?,?)",
          itemId, skillId);
    }
    return contributionId;
  }

  public UUID contributionItemId(UUID contributionId) {
    return jdbc.queryForObject(
        "select id from question_contribution_item where contribution_id=? order by id limit 1",
        UUID.class, contributionId);
  }

  /** Finds only plausible public-pool candidates; Java calculates a deterministic review score. */
  public List<Map<String, Object>> duplicateCandidates(String stem, String difficulty,
      List<UUID> skillIds) {
    return duplicateCandidates(stem, difficulty, skillIds, null);
  }

  public List<Map<String, Object>> duplicateCandidatesExcluding(String stem, String difficulty,
      List<UUID> skillIds, UUID excludedQuestionId) {
    return duplicateCandidates(stem, difficulty, skillIds, excludedQuestionId);
  }

  private List<Map<String, Object>> duplicateCandidates(String stem, String difficulty,
      List<UUID> skillIds, UUID excludedQuestionId) {
    String placeholders = String.join(",", java.util.Collections.nCopies(skillIds.size(), "?"));
    String sql = """
        select q.id question_id, v.id question_version_id, v.stem, v.difficulty,
               coalesce(string_agg(distinct qvs.skill_id::text, ','), '') skill_ids
          from question q
          join question_version v on v.question_id=q.id
          left join question_version_skill qvs on qvs.question_version_id=v.id
         where q.status='APPROVED' and q.visibility='PUBLIC'
           and q.usage_scope='GLOBAL' and v.status='APPROVED'
           and v.version_no=(select max(v2.version_no) from question_version v2
                              where v2.question_id=q.id and v2.status='APPROVED')
           and (cast(? as uuid) is null or q.id<>cast(? as uuid))
           and (v.difficulty=? or qvs.skill_id in (%s)
                or to_tsvector('simple',v.stem) @@ plainto_tsquery('simple',?))
         group by q.id,v.id
         order by v.created_at desc, q.id
         limit 300
        """.formatted(placeholders);
    List<Object> parameters = new ArrayList<>();
    parameters.add(excludedQuestionId);
    parameters.add(excludedQuestionId);
    parameters.add(difficulty);
    parameters.addAll(skillIds);
    parameters.add(stem);
    return jdbc.queryForList(sql, parameters.toArray());
  }

  public void recordDuplicateCandidate(UUID itemId, UUID questionId, UUID versionId, double score,
      java.util.Set<String> matchingTags, java.util.Set<String> matchingKeywords,
      boolean difficultyMatches) {
    jdbc.update("""
        insert into question_duplicate_candidate(
          contribution_item_id,existing_question_id,existing_question_version_id,similarity_score,
          matching_tags,matching_keywords,difficulty_matches)
        values(?,?,?,?::numeric,cast(? as jsonb),cast(? as jsonb),?)
        on conflict(contribution_item_id,existing_question_version_id) do nothing
        """, itemId, questionId, versionId, score, json(matchingTags), json(matchingKeywords), difficultyMatches);
  }

  public boolean hasDuplicateCandidates(UUID itemId) {
    return Boolean.TRUE.equals(jdbc.queryForObject(
        "select exists(select 1 from question_duplicate_candidate where contribution_item_id=?)",
        Boolean.class, itemId));
  }

  public void setDuplicateCheckResult(UUID itemId, boolean hasCandidates) {
    jdbc.update("""
        update question_contribution_item
           set duplicate_status=?,duplicate_checked_at=now()
         where id=?
        """, hasCandidates ? "MATCH_FOUND" : "NO_MATCH", itemId);
  }

  public UUID contributor(UUID contributionId) {
    return jdbc.queryForObject(
        "select contributor_user_id from question_contribution where id=?", UUID.class, contributionId);
  }

  public void decideDuplicate(UUID candidateId, UUID reviewerId, String decision, String reason) {
    int updated = jdbc.update("""
        update question_duplicate_candidate
           set decision=?,reviewed_by_user_id=?,review_reason=?,reviewed_at=now()
         where id=? and decision='PENDING'
        """, decision, reviewerId, reason, candidateId);
    if (updated != 1) {
      if (!Boolean.TRUE.equals(jdbc.queryForObject(
          "select exists(select 1 from question_duplicate_candidate where id=?)", Boolean.class, candidateId))) {
        throw new org.springframework.dao.EmptyResultDataAccessException(1);
      }
      throw BusinessException.conflict("DUPLICATE_CANDIDATE_ALREADY_DECIDED",
          "This duplicate candidate already has a review decision");
    }
  }

  public List<Map<String, Object>> reviewQueue() {
    List<Map<String, Object>> queue = jdbc.queryForList("""
        select c.id,c.contributor_user_id,c.source_type,c.source_id,c.requested_visibility visibility,
               c.status,c.submitted_at created_at,c.decision_reason reason,
               i.id item_id,i.proposed_stem stem,i.proposed_explanation,
               i.proposed_options::text options_json,i.difficulty,i.duplicate_status,i.target_question_id,
               coalesce(string_agg(distinct cs.skill_id::text, ','), '') skill_ids
          from question_contribution c
          join question_contribution_item i on i.contribution_id=c.id
          left join question_contribution_skill cs on cs.contribution_item_id=i.id
         where c.status='PENDING'
         group by c.id,i.id
         order by c.submitted_at,c.id
        """);
    for (Map<String, Object> item : queue) {
      item.put("duplicate_candidates", duplicateCandidatesForItem((UUID) item.get("item_id")));
    }
    return queue;
  }

  public List<Map<String, Object>> duplicateCandidatesForItem(UUID itemId) {
    return jdbc.queryForList("""
        select dc.id candidate_id,dc.existing_question_id,dc.existing_question_version_id,
               dc.similarity_score,dc.matching_tags::text matching_tags,
               dc.matching_keywords::text matching_keywords,dc.difficulty_matches,dc.decision,
               dc.review_reason,dc.reviewed_at,v.stem existing_stem,v.difficulty existing_difficulty
          from question_duplicate_candidate dc
          join question_version v on v.id=dc.existing_question_version_id
         where dc.contribution_item_id=?
         order by dc.similarity_score desc,dc.id
        """, itemId);
  }

  public List<Map<String, Object>> mine(UUID contributorId) {
    return jdbc.queryForList("""
        select c.id,c.source_type,c.source_id,c.requested_visibility visibility,c.status,
               c.submitted_at created_at,c.decision_reason reason,i.id item_id,
               i.proposed_stem stem,i.proposed_explanation,i.proposed_options::text options_json,
               i.difficulty,i.duplicate_status,i.target_question_id,
               coalesce(string_agg(distinct s.skill_id::text, ','), '') skill_ids
          from question_contribution c
          join question_contribution_item i on i.contribution_id=c.id
          left join question_contribution_skill s on s.contribution_item_id=i.id
         where c.contributor_user_id=?
         group by c.id,i.id
         order by c.submitted_at desc,c.id
        """, contributorId);
  }

  public Map<String, Object> contribution(UUID contributionId) {
    Map<String, Object> result = jdbc.queryForMap("""
        select c.id,c.contributor_user_id,c.source_type,c.source_id,c.requested_visibility visibility,
               c.status,c.submitted_at created_at,c.decision_reason reason,c.reviewer_user_id,c.decided_at,
               i.id item_id,i.proposed_stem stem,i.proposed_explanation,
               i.proposed_options::text options_json,i.difficulty,i.duplicate_status,i.target_question_id
          from question_contribution c
          join question_contribution_item i on i.contribution_id=c.id
         where c.id=?
        """, contributionId);
    UUID itemId = (UUID) result.get("item_id");
    result.put("skill_ids", jdbc.queryForList(
        "select skill_id from question_contribution_skill where contribution_item_id=? order by skill_id",
        UUID.class, itemId));
    result.put("duplicate_candidates", duplicateCandidatesForItem(itemId));
    return result;
  }

  public UUID contributionOwner(UUID contributionId) {
    return jdbc.queryForObject(
        "select contributor_user_id from question_contribution where id=?", UUID.class, contributionId);
  }

  public Map<String, Object> questionContext(UUID questionId) {
    return jdbc.queryForMap("""
        select id,created_by_user_id,status,visibility,usage_scope,scope_course_id,
               scope_community_content_id
          from question where id=?
        """, questionId);
  }

  public List<Map<String, Object>> versions(UUID questionId, boolean includePrivate) {
    return jdbc.queryForList("""
        select id,question_id,version_no,stem,explanation,difficulty,status,created_at
          from question_version where question_id=? and (? or status='APPROVED')
         order by version_no desc
        """, questionId, includePrivate);
  }

  /**
   * Makes a reviewed contribution available in its allowed scope. A confirmed duplicate is
   * retained as a private new question; the existing public question is never changed.
   */
  public UUID review(UUID contributionId, UUID reviewerId, boolean approve, String reason) {
    Map<String, Object> contribution;
    try {
      contribution = jdbc.queryForMap(
          "select * from question_contribution where id=? for update", contributionId);
    } catch (org.springframework.dao.EmptyResultDataAccessException exception) {
      throw BusinessException.notFound("QUESTION_CONTRIBUTION_NOT_FOUND", "Question contribution was not found");
    }
    if (!"PENDING".equals(contribution.get("status"))) {
      throw BusinessException.conflict("QUESTION_CONTRIBUTION_ALREADY_DECIDED",
          "Only pending contributions can be reviewed");
    }
    List<Map<String, Object>> items = jdbc.queryForList(
        "select * from question_contribution_item where contribution_id=? order by id", contributionId);
    if (items.isEmpty()) {
      throw BusinessException.conflict("QUESTION_CONTRIBUTION_EMPTY", "Contribution contains no question items");
    }
    for (Map<String, Object> item : items) {
      UUID itemId = (UUID) item.get("id");
      String sourceType = String.valueOf(contribution.get("source_type"));
      String requestedVisibility = String.valueOf(contribution.get("requested_visibility"));
      List<Map<String, Object>> candidates = jdbc.queryForList(
          "select decision from question_duplicate_candidate where contribution_item_id=?", itemId);
      if (approve && item.get("target_question_id") == null
          && "DIRECT".equals(sourceType) && "PUBLIC".equals(requestedVisibility)
          && candidates.stream().anyMatch(row -> "PENDING".equals(row.get("decision")))) {
        throw BusinessException.conflict("DUPLICATE_REVIEW_REQUIRED",
            "Decide every duplicate candidate before approving a public question");
      }
      boolean confirmedDuplicate = candidates.stream().anyMatch(row -> "DUPLICATE".equals(row.get("decision")));
      if (confirmedDuplicate) {
        jdbc.update("update question_contribution_item set duplicate_status='CONFIRMED_DUPLICATE',"
            + "duplicate_decision_by_user_id=?,duplicate_decision_reason=? where id=?",
            reviewerId, reason, itemId);
      } else if (!candidates.isEmpty()) {
        jdbc.update("update question_contribution_item set duplicate_status='NO_MATCH',"
            + "duplicate_decision_by_user_id=?,duplicate_decision_reason=? where id=?",
            reviewerId, reason, itemId);
      }

      if (approve) createApprovedQuestion(contribution, item, reviewerId, confirmedDuplicate);
    }
    String decision = approve ? "APPROVED" : "REJECTED";
    jdbc.update("""
        update question_contribution
           set status=?,reviewer_user_id=?,decision_reason=?,decided_at=now()
         where id=?
        """, decision, reviewerId, reason, contributionId);
    jdbc.update("""
        insert into question_review_event(contribution_id,reviewer_user_id,decision,reason)
        values(?,?,?,?)
        """, contributionId, reviewerId, decision, reason);
    return contributionId;
  }

  private void createApprovedQuestion(Map<String, Object> contribution, Map<String, Object> item,
      UUID reviewerId, boolean confirmedDuplicate) {
    UUID targetQuestionId = (UUID) item.get("target_question_id");
    String sourceType = String.valueOf(contribution.get("source_type"));
    UUID sourceId = (UUID) contribution.get("source_id");
    String visibility = String.valueOf(contribution.get("requested_visibility"));
    String usageScope = "GLOBAL";
    UUID courseScope = null;
    UUID communityScope = null;

    if ("COURSE_QUIZ".equals(sourceType)) {
      visibility = "PRIVATE";
      usageScope = "COURSE_ONLY";
      courseScope = courseForQuiz(sourceId);
    } else if ("COMMUNITY_QUIZ".equals(sourceType)) {
      visibility = "PRIVATE";
      usageScope = "COMMUNITY_ONLY";
      communityScope = sourceId;
    } else if ("LEARNER_RESOURCE".equals(sourceType)) {
      visibility = "PRIVATE";
    }
    if (confirmedDuplicate) visibility = "PRIVATE";

    UUID questionId;
    int versionNo;
    if (targetQuestionId != null) {
      Map<String, Object> existing = jdbc.queryForMap(
          "select id,status,created_by_user_id from question where id=? for update", targetQuestionId);
      if (!"APPROVED".equals(existing.get("status"))) {
        throw BusinessException.conflict("QUESTION_NOT_EDITABLE", "Only an approved question can receive a new version");
      }
      if (!contribution.get("contributor_user_id").equals(existing.get("created_by_user_id"))) {
        throw BusinessException.forbidden("QUESTION_OWNER_REQUIRED", "Only the question author may submit a new version");
      }
      questionId = targetQuestionId;
      versionNo = jdbc.queryForObject(
          "select coalesce(max(version_no),0)+1 from question_version where question_id=?",
          Integer.class, questionId);
    } else {
      UUID bankId = jdbc.queryForObject(
          "select id from question_bank where singleton_key=true", UUID.class);
      questionId = jdbc.queryForObject("""
          insert into question(bank_id,created_by_user_id,status,visibility,usage_scope,scope_course_id,scope_community_content_id)
          values(?,?,'DRAFT',?,?,?,?) returning id
          """, UUID.class, bankId, contribution.get("contributor_user_id"), visibility,
          usageScope, courseScope, communityScope);
      versionNo = 1;
    }
    UUID versionId = jdbc.queryForObject("""
        insert into question_version(question_id,version_no,stem,explanation,difficulty,status)
        values(?,?,?,?,?,'DRAFT') returning id
        """, UUID.class, questionId, versionNo, item.get("proposed_stem"), item.get("proposed_explanation"),
        item.get("difficulty"));

    List<Map<String, Object>> options = parseOptions(item.get("proposed_options"));
    int position = 1;
    int correct = 0;
    for (Map<String, Object> option : options) {
      boolean isCorrect = Boolean.TRUE.equals(option.get("isCorrect"))
          || Boolean.TRUE.equals(option.get("correct"));
      if (isCorrect) correct++;
      jdbc.update("insert into question_option(question_version_id,position,body,is_correct) values(?,?,?,?)",
          versionId, position++, option.get("body"), isCorrect);
    }
    if (options.size() < 2 || correct == 0) {
      throw BusinessException.conflict("INVALID_QUESTION_OPTIONS", "Approved question needs at least two options and one correct answer");
    }
    List<UUID> skillIds = jdbc.query(
        "select skill_id from question_contribution_skill where contribution_item_id=? order by skill_id",
        (rs, row) -> rs.getObject(1, UUID.class), (UUID) item.get("id"));
    for (UUID skillId : skillIds) {
      jdbc.update("insert into question_version_skill(question_version_id,skill_id,weight) values(?,?,1)",
          versionId, skillId);
    }
    jdbc.update("update question_version set status='APPROVED' where id=?", versionId);
    if (targetQuestionId == null) jdbc.update("update question set status='APPROVED' where id=?", questionId);
    jdbc.update("update question_contribution_item set question_id=?,approved_question_version_id=? where id=?",
        questionId, versionId, item.get("id"));
  }

  public List<Map<String, Object>> search(String term, String difficulty, int limit, UUID actorId) {
    return jdbc.queryForList("""
        select q.id question_id,q.visibility,q.usage_scope,v.id question_version_id,v.version_no,
               v.stem,v.explanation,v.difficulty,
               (q.created_by_user_id=cast(? as uuid)) is_owned
          from question q
          join question_version v on v.question_id=q.id
         where q.status='APPROVED' and v.status='APPROVED'
           and v.version_no=(select max(v2.version_no) from question_version v2
                              where v2.question_id=q.id and v2.status='APPROVED')
           and (q.visibility='PUBLIC' or (q.created_by_user_id=cast(? as uuid) and q.visibility='PRIVATE'))
           and (cast(? as text) is null or v.stem ilike '%'||?||'%')
           and (cast(? as text) is null or v.difficulty=?)
         order by v.created_at desc,q.id
         limit ?
        """, actorId, actorId, term, term, difficulty, difficulty, limit);
  }

  public Map<String, Object> versionDetail(UUID versionId) {
    return jdbc.queryForMap("""
        select q.id question_id,q.bank_id,q.created_by_user_id,q.status question_status,
               q.visibility,q.usage_scope,v.id version_id,v.version_no,v.stem,v.explanation,
               v.difficulty,v.status version_status,v.created_at
          from question_version v join question q on q.id=v.question_id
         where v.id=?
        """, versionId);
  }

  public UUID latestApprovedVersionId(UUID questionId) {
    return jdbc.queryForObject("""
        select id from question_version
         where question_id=? and status='APPROVED'
         order by version_no desc limit 1
        """, UUID.class, questionId);
  }

  public List<Map<String, Object>> options(UUID versionId, boolean includeCorrect) {
    return jdbc.queryForList("""
        select id,position,body,case when ? then is_correct else null end correct
          from question_option where question_version_id=? order by position
        """, includeCorrect, versionId);
  }

  public List<Map<String, Object>> versionSkills(UUID versionId) {
    return jdbc.queryForList("""
        select s.id skill_id,s.code,s.name,vs.weight
          from question_version_skill vs join skill s on s.id=vs.skill_id
         where vs.question_version_id=? order by s.name
        """, versionId);
  }

  private List<Map<String, Object>> parseOptions(Object value) {
    try {
      String raw = value instanceof org.postgresql.util.PGobject pg ? pg.getValue() : String.valueOf(value);
      return mapper.readValue(raw, mapper.getTypeFactory().constructCollectionType(List.class, Map.class));
    } catch (Exception exception) {
      throw BusinessException.conflict("INVALID_QUESTION_OPTIONS", "Question options could not be read");
    }
  }

  private String json(Object value) {
    try {
      return mapper.writeValueAsString(value);
    } catch (JsonProcessingException exception) {
      throw new IllegalArgumentException("Could not serialize question data", exception);
    }
  }
}

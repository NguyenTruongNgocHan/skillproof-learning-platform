package com.skillproof.backend.question.application;

import com.skillproof.backend.common.application.RequestValues;
import com.skillproof.backend.common.domain.BusinessException;
import com.skillproof.backend.identity.domain.AuthenticatedActor;
import com.skillproof.backend.motivation.application.MotivationService;
import com.skillproof.backend.motivation.domain.MotivationEventType;
import com.skillproof.backend.organization.application.PermissionService;
import com.skillproof.backend.organization.domain.CoursePermission;
import com.skillproof.backend.question.infrastructure.QuestionJdbcRepository;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Use cases for one shared question bank, immutable versions, and reviewed contributions. */
@Service
public class QuestionService {
  private static final List<String> DIFFICULTIES =
      List.of("VERY_EASY", "EASY", "MEDIUM", "HARD", "VERY_HARD");
  private static final Pattern WORDS = Pattern.compile("[\\p{L}\\p{N}+#.-]{2,}");

  private final QuestionJdbcRepository repository;
  private final PermissionService permissions;
  private final MotivationService motivation;

  public QuestionService(QuestionJdbcRepository repository, PermissionService permissions,
      MotivationService motivation) {
    this.repository = repository;
    this.permissions = permissions;
    this.motivation = motivation;
  }

  @Transactional
  public UUID contribute(AuthenticatedActor actor, Map<String, Object> body) {
    String sourceType = text(body.getOrDefault("sourceType", "DIRECT")).toUpperCase(Locale.ROOT);
    if (!List.of("DIRECT", "COURSE_QUIZ", "COMMUNITY_QUIZ", "LEARNER_RESOURCE").contains(sourceType)) {
      throw BusinessException.badRequest("INVALID_SOURCE_TYPE", "Unsupported question contribution source");
    }
    String difficulty = RequestValues.requiredText(body, "difficulty", 16).toUpperCase(Locale.ROOT);
    if (!DIFFICULTIES.contains(difficulty)) {
      throw BusinessException.badRequest("INVALID_DIFFICULTY", "Unsupported question difficulty");
    }

    UUID sourceId = RequestValues.uuid(body, "sourceId", false);
    validateSource(actor, sourceType, sourceId);
    String requestedVisibility = text(body.getOrDefault("visibility", "PRIVATE")).toUpperCase(Locale.ROOT);
    if (!List.of("PRIVATE", "PUBLIC").contains(requestedVisibility)) {
      throw BusinessException.badRequest("INVALID_QUESTION_VISIBILITY", "Visibility must be PRIVATE or PUBLIC");
    }

    List<Map<String, Object>> options = validateOptions(body.get("options"));
    List<UUID> skills = skillIds(body.get("skillIds"));
    String stem = RequestValues.requiredText(body, "stem", 100_000);
    String explanation = RequestValues.optionalText(body, "explanation", 100_000);

    // Course and community questions are always private and scoped to their source.
    // The client cannot widen their scope by changing a request field.
    String effectiveVisibility = sourceType.equals("DIRECT") ? requestedVisibility : "PRIVATE";
    UUID contributionId = repository.createContribution(actor.userId(), sourceType, sourceId,
        null, effectiveVisibility, stem, explanation, difficulty, options, skills);

    if (sourceType.equals("DIRECT") && effectiveVisibility.equals("PUBLIC")) {
      checkDuplicateCandidates(contributionId, stem, difficulty, skills, null);
    }
    return contributionId;
  }

  @Transactional
  public UUID submitRevision(AuthenticatedActor actor, UUID questionId, Map<String, Object> body) {
    Map<String, Object> question;
    try {
      question = repository.questionContext(questionId);
    } catch (EmptyResultDataAccessException exception) {
      throw BusinessException.notFound("QUESTION_NOT_FOUND", "Question was not found");
    }
    if (!actor.userId().equals(question.get("created_by_user_id"))) {
      throw BusinessException.forbidden("QUESTION_OWNER_REQUIRED", "Only the question author may submit a new version");
    }
    if (!"APPROVED".equals(question.get("status"))) {
      throw BusinessException.conflict("QUESTION_NOT_EDITABLE", "Only an approved question can receive a new version");
    }
    String difficulty = RequestValues.requiredText(body, "difficulty", 16).toUpperCase(Locale.ROOT);
    if (!DIFFICULTIES.contains(difficulty)) {
      throw BusinessException.badRequest("INVALID_DIFFICULTY", "Unsupported question difficulty");
    }
    List<Map<String, Object>> options = validateOptions(body.get("options"));
    List<UUID> skills = skillIds(body.get("skillIds"));
    String stem = RequestValues.requiredText(body, "stem", 100_000);
    String visibility = String.valueOf(question.get("visibility"));
    UUID contributionId = repository.createContribution(actor.userId(), "DIRECT", null, questionId,
        visibility, stem, RequestValues.optionalText(body, "explanation", 100_000), difficulty,
        options, skills);
    if ("PUBLIC".equals(visibility)) {
      checkDuplicateCandidates(contributionId, stem, difficulty, skills, questionId);
    }
    return contributionId;
  }

  @Transactional(readOnly = true)
  public List<Map<String, Object>> versions(AuthenticatedActor actor, UUID questionId) {
    Map<String, Object> question;
    try {
      question = repository.questionContext(questionId);
    } catch (EmptyResultDataAccessException exception) {
      throw BusinessException.notFound("QUESTION_NOT_FOUND", "Question was not found");
    }
    boolean isOwner = actor != null && actor.userId().equals(question.get("created_by_user_id"));
    boolean isPublic = "APPROVED".equals(question.get("status"))
        && "PUBLIC".equals(question.get("visibility"));
    if (!isOwner && !isPublic) {
      throw BusinessException.notFound("QUESTION_NOT_FOUND", "Question was not found");
    }
    return repository.versions(questionId, isOwner);
  }

  @Transactional
  public UUID review(AuthenticatedActor actor, UUID contributionId, Map<String, Object> body) {
    permissions.requireAdmin(actor);
    boolean approved = RequestValues.bool(body, "approved", false);
    String reason = RequestValues.optionalText(body, "reason", 10_000);
    if (!approved && (reason == null || reason.isBlank())) {
      throw BusinessException.badRequest("REJECTION_REASON_REQUIRED", "A rejection reason is required");
    }
    UUID contributor;
    try {
      contributor = repository.contributor(contributionId);
    } catch (EmptyResultDataAccessException exception) {
      throw BusinessException.notFound("QUESTION_CONTRIBUTION_NOT_FOUND", "Question contribution was not found");
    }
    UUID result = repository.review(contributionId, actor.userId(), approved, reason);
    if (approved) {
      motivation.awardForEvent(contributor, MotivationEventType.QUESTION_APPROVED,
          "QUESTION_CONTRIBUTION", contributionId, Instant.now());
    }
    return result;
  }

  @Transactional
  public void decideDuplicate(AuthenticatedActor actor, UUID candidateId, Map<String, Object> body) {
    permissions.requireAdmin(actor);
    String decision = RequestValues.requiredText(body, "decision", 20).toUpperCase(Locale.ROOT);
    if (!List.of("DUPLICATE", "NOT_DUPLICATE").contains(decision)) {
      throw BusinessException.badRequest("INVALID_DUPLICATE_DECISION", "Decision must be DUPLICATE or NOT_DUPLICATE");
    }
    String reason = RequestValues.requiredText(body, "reason", 2_000);
    try {
      repository.decideDuplicate(candidateId, actor.userId(), decision, reason);
    } catch (EmptyResultDataAccessException exception) {
      throw BusinessException.notFound("DUPLICATE_CANDIDATE_NOT_FOUND", "Duplicate candidate was not found");
    }
  }

  @Transactional(readOnly = true)
  public List<Map<String, Object>> queue(AuthenticatedActor actor) {
    permissions.requireAdmin(actor);
    return repository.reviewQueue();
  }

  @Transactional(readOnly = true)
  public List<Map<String, Object>> mine(AuthenticatedActor actor) {
    return repository.mine(actor.userId());
  }

  @Transactional(readOnly = true)
  public Map<String, Object> detail(AuthenticatedActor actor, UUID contributionId) {
    UUID owner;
    try {
      owner = repository.contributionOwner(contributionId);
    } catch (EmptyResultDataAccessException exception) {
      throw BusinessException.notFound("QUESTION_CONTRIBUTION_NOT_FOUND", "Question contribution was not found");
    }
    if (!actor.userId().equals(owner)) permissions.requireAdmin(actor);
    return repository.contribution(contributionId);
  }

  @Transactional(readOnly = true)
  public List<Map<String, Object>> search(AuthenticatedActor actor, String query, String difficulty,
      int limit) {
    if (difficulty != null && !DIFFICULTIES.contains(difficulty.toUpperCase(Locale.ROOT))) {
      throw BusinessException.badRequest("INVALID_DIFFICULTY", "Unsupported question difficulty");
    }
    return repository.search(query, difficulty == null ? null : difficulty.toUpperCase(Locale.ROOT),
        Math.min(100, Math.max(1, limit)), actor == null ? null : actor.userId());
  }

  @Transactional(readOnly = true)
  public Map<String, Object> questionDetail(AuthenticatedActor actor, UUID versionId) {
    Map<String, Object> detail;
    try {
      detail = repository.versionDetail(versionId);
    } catch (EmptyResultDataAccessException exception) {
      throw BusinessException.notFound("QUESTION_VERSION_NOT_FOUND", "Question version was not found");
    }
    boolean publicApproved = "APPROVED".equals(detail.get("question_status"))
        && "APPROVED".equals(detail.get("version_status"))
        && "PUBLIC".equals(detail.get("visibility"));
    boolean owner = actor != null && actor.userId().equals(detail.get("created_by_user_id"));
    if (!publicApproved && !owner) {
      throw BusinessException.notFound("QUESTION_VERSION_NOT_FOUND", "Question version was not found");
    }
    return questionDetailResponse(detail, owner);
  }

  @Transactional(readOnly = true)
  public Map<String, Object> latestQuestionDetail(AuthenticatedActor actor, UUID questionId) {
    UUID versionId;
    try {
      versionId = repository.latestApprovedVersionId(questionId);
    } catch (EmptyResultDataAccessException exception) {
      throw BusinessException.notFound("QUESTION_NOT_FOUND", "Question was not found");
    }
    return questionDetail(actor, versionId);
  }

  private Map<String, Object> questionDetailResponse(Map<String, Object> detail, boolean owner) {
    UUID versionId = (UUID) detail.get("version_id");
    Map<String, Object> question = new java.util.LinkedHashMap<>();
    question.put("id", detail.get("question_id"));
    question.put("bank_id", detail.get("bank_id"));
    question.put("bank_owner", detail.get("created_by_user_id"));
    Map<String, Object> version = new java.util.LinkedHashMap<>();
    version.put("id", versionId);
    version.put("question_id", detail.get("question_id"));
    version.put("version_no", detail.get("version_no"));
    version.put("stem", detail.get("stem"));
    version.put("explanation", detail.get("explanation"));
    version.put("difficulty", detail.get("difficulty"));
    version.put("created_at", detail.get("created_at"));
    return Map.of("question", question, "version", version,
        "options", repository.options(versionId, owner),
        "skills", repository.versionSkills(versionId));
  }

  @Transactional(readOnly = true)
  public List<Map<String, Object>> options(UUID versionId) {
    return repository.options(versionId, false);
  }

  private void validateSource(AuthenticatedActor actor, String sourceType, UUID sourceId) {
    if (sourceType.equals("DIRECT") && sourceId != null) {
      throw BusinessException.badRequest("UNEXPECTED_SOURCE_ID", "Direct contributions must not specify sourceId");
    }
    if (!sourceType.equals("DIRECT") && sourceId == null) {
      throw BusinessException.badRequest("SOURCE_ID_REQUIRED", "This contribution source requires sourceId");
    }
    try {
      switch (sourceType) {
        case "COURSE_QUIZ" -> permissions.requireCoursePermission(actor,
            repository.courseForQuiz(sourceId), CoursePermission.EDIT);
        case "COMMUNITY_QUIZ" -> {
          if (!repository.communityAuthor(sourceId, actor.userId())) {
            throw BusinessException.forbidden("CONTENT_AUTHOR_REQUIRED", "Only the content author may contribute its questions");
          }
        }
        case "LEARNER_RESOURCE" -> {
          if (!repository.libraryAuthor(sourceId, actor.userId())) {
            throw BusinessException.forbidden("RESOURCE_AUTHOR_REQUIRED", "Only the resource author may contribute its questions");
          }
        }
        default -> { }
      }
    } catch (EmptyResultDataAccessException exception) {
      throw BusinessException.notFound("QUESTION_SOURCE_NOT_FOUND", "Question source was not found");
    }
  }

  private List<Map<String, Object>> validateOptions(Object raw) {
    if (!(raw instanceof List<?> values) || values.size() < 2 || values.size() > 20) {
      throw BusinessException.badRequest("QUESTION_OPTIONS_REQUIRED", "A question must contain between 2 and 20 options");
    }
    Set<String> uniqueBodies = new HashSet<>();
    int correctCount = 0;
    List<Map<String, Object>> options = new ArrayList<>();
    for (Object value : values) {
      if (!(value instanceof Map<?, ?> row)) {
        throw BusinessException.badRequest("INVALID_QUESTION_OPTION", "Every option must be an object");
      }
      String body = row.get("body") == null ? "" : String.valueOf(row.get("body")).trim();
      if (body.isEmpty() || body.length() > 10_000 || !uniqueBodies.add(body.toLowerCase(Locale.ROOT))) {
        throw BusinessException.badRequest("INVALID_QUESTION_OPTION", "Option text must be non-empty and unique");
      }
      boolean correct = Boolean.TRUE.equals(row.get("isCorrect")) || Boolean.TRUE.equals(row.get("correct"));
      if (correct) correctCount++;
      options.add(Map.of("body", body, "isCorrect", correct));
    }
    if (correctCount == 0) {
      throw BusinessException.badRequest("CORRECT_OPTION_REQUIRED", "At least one answer option must be correct");
    }
    return options;
  }

  private List<UUID> skillIds(Object raw) {
    if (!(raw instanceof List<?> values) || values.isEmpty() || values.size() > 20) {
      throw BusinessException.badRequest("QUESTION_SKILL_REQUIRED", "Add between 1 and 20 active skill tags");
    }
    LinkedHashSet<UUID> ids = new LinkedHashSet<>();
    for (Object value : values) {
      UUID id;
      try {
        id = UUID.fromString(String.valueOf(value));
      } catch (IllegalArgumentException exception) {
        throw BusinessException.badRequest("INVALID_SKILL_ID", "skillIds must contain UUID values");
      }
      if (!ids.add(id)) throw BusinessException.badRequest("DUPLICATE_SKILL", "skillIds must be unique");
      if (!repository.activeSkill(id)) throw BusinessException.badRequest("INVALID_SKILL_ID", "Skill is missing or inactive");
    }
    return List.copyOf(ids);
  }

  private DuplicateScore score(String proposedStem, String proposedDifficulty, List<UUID> proposedSkills,
      Map<String, Object> candidate) {
    Set<String> currentSkills = new HashSet<>();
    String rawSkills = String.valueOf(candidate.getOrDefault("skill_ids", ""));
    for (String skill : rawSkills.split(",")) if (!skill.isBlank()) currentSkills.add(skill.trim());
    Set<String> proposedSkillValues = proposedSkills.stream().map(UUID::toString).collect(java.util.stream.Collectors.toSet());
    Set<String> commonSkills = new HashSet<>(proposedSkillValues);
    commonSkills.retainAll(currentSkills);
    Set<String> skillUnion = new HashSet<>(proposedSkillValues);
    skillUnion.addAll(currentSkills);
    double skillScore = (double) commonSkills.size() / Math.max(1, skillUnion.size());

    Set<String> proposedWords = tokens(proposedStem);
    Set<String> existingWords = tokens(String.valueOf(candidate.get("stem")));
    Set<String> commonWords = new HashSet<>(proposedWords);
    commonWords.retainAll(existingWords);
    Set<String> wordUnion = new HashSet<>(proposedWords);
    wordUnion.addAll(existingWords);
    double keywordScore = (double) commonWords.size() / Math.max(1, wordUnion.size());

    boolean sameDifficulty = proposedDifficulty.equals(String.valueOf(candidate.get("difficulty")));
    double score = .45 * skillScore + .25 * (sameDifficulty ? 1 : 0) + .30 * keywordScore;
    return new DuplicateScore(Math.min(1, score), commonSkills, commonWords, sameDifficulty);
  }

  private void checkDuplicateCandidates(UUID contributionId, String stem, String difficulty,
      List<UUID> skills, UUID excludedQuestionId) {
    UUID itemId = repository.contributionItemId(contributionId);
    List<Map<String, Object>> candidates = excludedQuestionId == null
        ? repository.duplicateCandidates(stem, difficulty, skills)
        : repository.duplicateCandidatesExcluding(stem, difficulty, skills, excludedQuestionId);
    for (Map<String, Object> candidate : candidates) {
      DuplicateScore duplicate = score(stem, difficulty, skills, candidate);
      if (duplicate.value() >= 0.28) {
        repository.recordDuplicateCandidate(itemId,
            (UUID) candidate.get("question_id"), (UUID) candidate.get("question_version_id"),
            duplicate.value(), duplicate.tags(), duplicate.keywords(), duplicate.difficultyMatches());
      }
    }
    repository.setDuplicateCheckResult(itemId, repository.hasDuplicateCandidates(itemId));
  }

  private Set<String> tokens(String value) {
    Set<String> words = new HashSet<>();
    var matcher = WORDS.matcher(value.toLowerCase(Locale.ROOT));
    while (matcher.find()) words.add(matcher.group());
    return words;
  }

  private String text(Object value) { return String.valueOf(value).trim(); }

  private record DuplicateScore(double value, Set<String> tags, Set<String> keywords,
      boolean difficultyMatches) {}
}

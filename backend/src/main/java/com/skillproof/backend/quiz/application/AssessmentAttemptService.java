package com.skillproof.backend.quiz.application;

import com.skillproof.backend.common.application.RequestValues;
import com.skillproof.backend.common.domain.BusinessException;
import com.skillproof.backend.course.application.CourseEnrollmentService;
import com.skillproof.backend.identity.domain.AuthenticatedActor;
import com.skillproof.backend.quiz.infrastructure.QuizJdbcRepository;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Final assessment attempts, including written final-assignment submission. */
@Service
public class AssessmentAttemptService {
  private final QuizJdbcRepository repository;
  private final AssessmentResultService results;
  private final CourseEnrollmentService enrollmentService;

  public AssessmentAttemptService(QuizJdbcRepository repository, AssessmentResultService results,
      CourseEnrollmentService enrollmentService) {
    this.repository = repository;
    this.results = results;
    this.enrollmentService = enrollmentService;
  }

  @Transactional
  public UUID start(AuthenticatedActor actor, UUID assessmentId, UUID enrollmentId) {
    repository.ensureAssessmentAttemptAllowed(assessmentId, enrollmentId, actor.userId());
    return repository.startAssessment(assessmentId, enrollmentId, actor.userId());
  }

  @Transactional(readOnly = true)
  public List<Map<String,Object>> available(AuthenticatedActor actor, UUID enrollmentId) {
    if (!actor.userId().equals(repository.enrollmentLearner(enrollmentId)))
      throw BusinessException.forbidden("ENROLLMENT_OWNER_REQUIRED", "Enrollment belongs to another learner");
    return repository.availableAssessments(enrollmentId, actor.userId());
  }

  @Transactional(readOnly = true)
  public Map<String,Object> view(AuthenticatedActor actor, UUID attemptId) {
    requireOwner(actor, attemptId);
    Map<String,Object> context = repository.assessmentAttemptContext(attemptId);
    Map<String,Object> attempt = new java.util.LinkedHashMap<>();
    attempt.put("id", context.get("attempt_id"));
    attempt.put("assessment_id", context.get("assessment_id"));
    attempt.put("enrollment_id", context.get("enrollment_id"));
    attempt.put("attempt_no", context.get("attempt_no"));
    attempt.put("title", context.get("title"));
    attempt.put("status", context.get("status"));
    attempt.put("score_percent", context.get("score_percent"));
    attempt.put("started_at", context.get("started_at"));
    attempt.put("submitted_at", context.get("submitted_at"));
    attempt.put("learning_deadline_at", context.get("learning_deadline_at"));
    attempt.put("certification_deadline_at", context.get("certification_deadline_at"));
    attempt.put("pass_percent", context.get("pass_percent"));
    attempt.put("kind", repository.assessmentAssignmentCount((UUID) context.get("assessment_id")) > 0 ? "ASSIGNMENT" : "QUIZ");
    return Map.of("attempt", attempt,
        "questions", repository.assessmentAttemptQuestions(attemptId),
        "assignments", repository.assessmentAttemptAssignments(attemptId));
  }

  @Transactional(readOnly = true)
  public Map<String,Object> result(AuthenticatedActor actor, UUID attemptId) {
    requireOwner(actor, attemptId);
    Map<String,Object> context = repository.assessmentAttemptContext(attemptId);
    Object status = context.get("status");
    Map<String,Object> result = new java.util.LinkedHashMap<>();
    result.put("attemptId", attemptId);
    result.put("assessmentId", context.get("assessment_id"));
    result.put("kind", repository.assessmentAssignmentCount((UUID) context.get("assessment_id")) > 0 ? "ASSIGNMENT" : "QUIZ");
    result.put("status", status);
    result.put("scorePercent", context.get("score_percent"));
    result.put("passed", "PASSED".equals(status));
    result.put("timedOut", "EXPIRED".equals(status));
    return result;
  }

  @Transactional
  public void answer(AuthenticatedActor actor, UUID attemptId, Map<String, Object> body) {
    requireOwner(actor, attemptId);
    ensureWithinDeadlines(attemptId);
    repository.ensureAttemptOpen(attemptId, true);
    repository.answerAssessment(attemptId, RequestValues.uuid(body, "questionVersionId", true),
        uuidList(body.get("selectedOptionIds")));
  }

  @Transactional
  public double submit(AuthenticatedActor actor, UUID attemptId) {
    requireOwner(actor, attemptId);
    ensureWithinDeadlines(attemptId);
    repository.ensureAttemptOpen(attemptId, true);
    double score = repository.submitAssessment(attemptId);
    results.finalizeAttempt(attemptId);
    enrollmentService.evaluateCompletionForEnrollment(repository.attemptEnrollment(attemptId));
    return score;
  }

  @Transactional
  public UUID submitFinalAssignment(AuthenticatedActor actor, UUID attemptId, UUID assignmentId,
      Map<String, Object> body) {
    requireOwner(actor, attemptId);
    ensureWithinDeadlines(attemptId);
    repository.ensureAttemptOpen(attemptId, true);
    if (!repository.assessmentAttemptUsesAssignment(attemptId, assignmentId)) {
      throw BusinessException.badRequest("ASSIGNMENT_NOT_IN_ASSESSMENT",
          "The assignment is not part of this assessment attempt");
    }
    UUID enrollmentId = repository.attemptEnrollment(attemptId);
    Map<String, Object> policy = repository.finalAssignmentPolicy(assignmentId, enrollmentId);
    if (!List.of("ACTIVE", "COMPLETED").contains(policy.get("enrollment_status"))) {
      throw BusinessException.conflict("ENROLLMENT_NOT_ACTIVE", "Final assignment submissions require an active or completed enrollment");
    }
    Instant now = Instant.now();
    Object learningDeadline = policy.get("learning_deadline_at");
    if (learningDeadline != null && now.isAfter(asInstant(learningDeadline))) {
      throw BusinessException.conflict("LEARNING_DEADLINE_PASSED", "The course learning deadline has passed");
    }
    Object dueAfterDays = policy.get("due_after_days");
    if (dueAfterDays instanceof Number days
        && now.isAfter(asInstant(policy.get("enrolled_at")).plusSeconds(days.longValue() * 86400L))) {
      throw BusinessException.conflict("ASSIGNMENT_DEADLINE_PASSED", "The final assignment deadline has passed");
    }
    int submitted = repository.finalAssignmentSubmissionCount(assignmentId, enrollmentId);
    int maxSubmissions = ((Number) policy.get("max_submissions")).intValue();
    if (submitted >= maxSubmissions) {
      throw BusinessException.conflict("SUBMISSION_LIMIT_REACHED", "Assignment submission limit reached");
    }
    if (submitted > 0 && !Boolean.TRUE.equals(policy.get("allow_resubmission"))) {
      throw BusinessException.conflict("RESUBMISSION_DISABLED", "Assignment does not allow resubmission");
    }
    if (submitted > 0 && repository.hasUngradedFinalSubmission(assignmentId, enrollmentId)) {
      throw BusinessException.conflict("SUBMISSION_AWAITING_GRADE", "Wait for the current submission to be graded before resubmitting");
    }
    String answer = RequestValues.optionalText(body, "answerText", 100000);
    List<UUID> mediaIds = uuidList(body.getOrDefault("mediaAssetIds", List.of()));
    for (UUID mediaId : mediaIds) {
      if (!repository.usableMedia(mediaId, actor.userId())) {
        throw BusinessException.forbidden("MEDIA_NOT_USABLE", "Attached media must be owned by you or public and available");
      }
    }
    if (answer == null && mediaIds.isEmpty()) {
      throw BusinessException.badRequest("SUBMISSION_CONTENT_REQUIRED", "Provide written answer text or attached media");
    }
    return repository.submitFinalAssignment(attemptId, assignmentId, actor.userId(), answer, mediaIds);
  }

  private void requireOwner(AuthenticatedActor actor, UUID attemptId) {
    if (!actor.userId().equals(repository.attemptOwner(attemptId, true))) {
      throw BusinessException.forbidden("ATTEMPT_OWNER_REQUIRED", "Attempt belongs to another learner");
    }
  }

  private void ensureWithinDeadlines(UUID attemptId) {
    Map<String, Object> enrollment = repository.assessmentAttemptDeadlineState(attemptId);
    if (!List.of("ACTIVE", "COMPLETED").contains(enrollment.get("enrollment_status"))) {
      throw BusinessException.conflict("ENROLLMENT_NOT_ACTIVE", "Assessment requires an active or completed enrollment");
    }
    Instant now = Instant.now();
    Object learningDeadline = enrollment.get("learning_deadline_at");
    if (learningDeadline != null && now.isAfter(asInstant(learningDeadline))) {
      throw BusinessException.conflict("LEARNING_DEADLINE_PASSED", "The course learning deadline has passed");
    }
  }

  private Instant asInstant(Object value) {
    if (value instanceof Instant instant) return instant;
    if (value instanceof Timestamp timestamp) return timestamp.toInstant();
    if (value instanceof OffsetDateTime offsetDateTime) return offsetDateTime.toInstant();
    throw BusinessException.badRequest("INVALID_TIMESTAMP", "Timestamp could not be interpreted");
  }

  private List<UUID> uuidList(Object raw) {
    if (!(raw instanceof List<?> values)) {
      throw BusinessException.badRequest("OPTIONS_REQUIRED", "selectedOptionIds must be an array");
    }
    List<UUID> ids = new ArrayList<>();
    try {
      for (Object value : values) ids.add(UUID.fromString(String.valueOf(value)));
    } catch (RuntimeException ex) {
      throw BusinessException.badRequest("INVALID_OPTION_ID", "selectedOptionIds must contain UUID values");
    }
    return ids;
  }
}

package com.skillproof.backend.assignment.application;

import com.skillproof.backend.common.application.RequestValues;
import com.skillproof.backend.common.domain.BusinessException;
import com.skillproof.backend.identity.domain.AuthenticatedActor;
import com.skillproof.backend.assignment.infrastructure.AssignmentJdbcRepository;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.sql.Timestamp;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Learner submission and submission-history use cases. */
@Service
public class AssignmentSubmissionService {
  private final AssignmentJdbcRepository repository;

  public AssignmentSubmissionService(AssignmentJdbcRepository repository) {
    this.repository = repository;
  }

  @Transactional
  public UUID submit(AuthenticatedActor actor, UUID assignmentId, Map<String, Object> body) {
    UUID enrollmentId = RequestValues.uuid(body, "enrollmentId", true);
    Map<String, Object> assignment = repository.context(assignmentId);
    if (assignment.get("lesson_id") == null) {
      throw BusinessException.badRequest("FINAL_ASSIGNMENT_CONTEXT",
          "Final-only assignments are submitted through an assessment attempt");
    }
    if (!actor.userId().equals(repository.enrollmentLearner(enrollmentId))) {
      throw BusinessException.forbidden("ENROLLMENT_OWNER_REQUIRED", "Only the enrolled learner may submit");
    }
    Map<String, Object> policy = repository.submissionPolicy(assignmentId, enrollmentId);
    if (!"ACTIVE".equals(policy.get("enrollment_status"))) {
      throw BusinessException.conflict("ENROLLMENT_NOT_ACTIVE", "Assignment submissions require an active enrollment");
    }
    checkDeadline(policy);
    int existing = repository.lessonSubmissionCount(assignmentId, enrollmentId);
    int maxSubmissions = ((Number) assignment.get("max_submissions")).intValue();
    if (existing >= maxSubmissions) {
      throw BusinessException.conflict("SUBMISSION_LIMIT_REACHED", "Assignment submission limit reached");
    }
    if (existing > 0 && !Boolean.TRUE.equals(assignment.get("allow_resubmission"))) {
      throw BusinessException.conflict("RESUBMISSION_DISABLED", "Assignment does not allow resubmission");
    }
    if (existing > 0 && repository.hasUngradedLessonSubmission(assignmentId, enrollmentId)) {
      throw BusinessException.conflict("SUBMISSION_AWAITING_GRADE", "Wait for the current submission to be graded before resubmitting");
    }

    String answer = RequestValues.optionalText(body, "answerText", 100000);
    Object rawMediaIds = body.get("mediaAssetIds");
    if (answer == null && (!(rawMediaIds instanceof List<?> ids) || ids.isEmpty())) {
      throw BusinessException.badRequest("SUBMISSION_CONTENT_REQUIRED", "Provide written answer text or attached media");
    }
    UUID submissionId = repository.createSubmission(assignmentId, enrollmentId, answer);
    if (rawMediaIds instanceof List<?> mediaIds) {
      int position = 1;
      for (Object rawMediaId : mediaIds) {
        UUID mediaId = parseMediaId(rawMediaId);
        if (!repository.usableMedia(mediaId, actor.userId())) {
          throw BusinessException.forbidden("MEDIA_NOT_USABLE", "Attached media must be owned by you or public and available");
        }
        repository.addSubmissionMedia(submissionId, mediaId, position++);
      }
    }
    return submissionId;
  }

  public List<Map<String, Object>> mySubmissions(AuthenticatedActor actor, UUID enrollmentId) {
    if (!actor.userId().equals(repository.enrollmentLearner(enrollmentId))) {
      throw BusinessException.forbidden("ENROLLMENT_OWNER_REQUIRED", "Enrollment belongs to another learner");
    }
    return repository.mySubmissions(enrollmentId);
  }

  @Transactional(readOnly = true)
  public List<Map<String, Object>> available(AuthenticatedActor actor, UUID enrollmentId) {
    if (!actor.userId().equals(repository.enrollmentLearner(enrollmentId))) {
      throw BusinessException.forbidden("ENROLLMENT_OWNER_REQUIRED", "Enrollment belongs to another learner");
    }
    return repository.availableAssignments(enrollmentId);
  }

  @Transactional(readOnly = true)
  public List<Map<String, Object>> rubric(AuthenticatedActor actor, UUID assignmentId, UUID enrollmentId) {
    if (!repository.enrollmentOwnsAssignment(enrollmentId, assignmentId, actor.userId())) {
      throw BusinessException.notFound("ASSIGNMENT_NOT_AVAILABLE", "Assignment is not available in this enrollment");
    }
    return repository.rubric(assignmentId);
  }

  private UUID parseMediaId(Object rawValue) {
    try {
      return UUID.fromString(String.valueOf(rawValue));
    } catch (RuntimeException ex) {
      throw BusinessException.badRequest("INVALID_MEDIA_ID", "mediaAssetIds must be UUID values");
    }
  }

  private void checkDeadline(Map<String, Object> policy) {
    Object learningDeadline = policy.get("learning_deadline_at");
    if (learningDeadline != null && Instant.now().isAfter(asInstant(learningDeadline))) {
      throw BusinessException.conflict("LEARNING_DEADLINE_PASSED", "The course learning deadline has passed");
    }
    Object dueAfterDays = policy.get("due_after_days");
    if (dueAfterDays instanceof Number days) {
      Instant enrolledAt = asInstant(policy.get("enrolled_at"));
      if (Instant.now().isAfter(enrolledAt.plusSeconds(days.longValue() * 86400L))) {
        throw BusinessException.conflict("ASSIGNMENT_DEADLINE_PASSED", "The assignment submission deadline has passed");
      }
    }
  }

  private Instant asInstant(Object value) {
    if (value instanceof Instant instant) return instant;
    if (value instanceof Timestamp timestamp) return timestamp.toInstant();
    if (value instanceof OffsetDateTime offsetDateTime) return offsetDateTime.toInstant();
    throw BusinessException.badRequest("INVALID_TIMESTAMP", "Timestamp could not be interpreted");
  }
}

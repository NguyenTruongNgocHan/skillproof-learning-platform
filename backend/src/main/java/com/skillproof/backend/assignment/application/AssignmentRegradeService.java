package com.skillproof.backend.assignment.application;

import com.skillproof.backend.common.application.RequestValues;
import com.skillproof.backend.common.domain.BusinessException;
import com.skillproof.backend.identity.domain.AuthenticatedActor;
import com.skillproof.backend.assignment.infrastructure.AssignmentJdbcRepository;
import com.skillproof.backend.organization.application.PermissionService;
import com.skillproof.backend.organization.domain.CoursePermission;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Learner appeal and course-scoped grader decision workflow. */
@Service
public class AssignmentRegradeService {
  private final AssignmentJdbcRepository repository;
  private final PermissionService permissions;

  public AssignmentRegradeService(AssignmentJdbcRepository repository, PermissionService permissions) {
    this.repository = repository;
    this.permissions = permissions;
  }

  @Transactional
  public UUID request(AuthenticatedActor actor, UUID submissionId, Map<String, Object> body) {
    Map<String, Object> submission = repository.regradeSubmission(submissionId);
    if (!actor.userId().equals(submission.get("learner_id"))) {
      throw BusinessException.forbidden("SUBMISSION_OWNER_REQUIRED", "Only the submitting learner may request a regrade");
    }
    if (!"GRADED".equals(submission.get("status"))) {
      throw BusinessException.conflict("SUBMISSION_NOT_GRADED", "Only a graded submission can be appealed");
    }
    if (Boolean.TRUE.equals(submission.get("certificate_issued"))) {
      throw BusinessException.conflict("CERTIFICATE_ALREADY_ISSUED", "A submission cannot be regraded after its certificate has been issued");
    }
    if (repository.hasRegradeRequest(submissionId)) {
      throw BusinessException.conflict("REGRADE_ALREADY_REQUESTED", "A submission may have one regrade request");
    }
    String reason = RequestValues.requiredText(body, "reason", 4000);
    if (reason.trim().length() < 5) {
      throw BusinessException.badRequest("REGRADE_REASON_TOO_SHORT", "Explain the reason for the regrade request");
    }
    return repository.createRegradeRequest(submissionId, actor.userId(), reason.trim());
  }

  @Transactional(readOnly = true)
  public List<Map<String, Object>> queue(AuthenticatedActor actor, UUID courseId) {
    permissions.requireCoursePermission(actor, courseId, CoursePermission.GRADE_ASSIGNMENTS);
    return repository.regradeQueue(courseId);
  }

  @Transactional
  public void decide(AuthenticatedActor actor, UUID requestId, Map<String, Object> body) {
    Map<String, Object> request = repository.regradeRequest(requestId);
    UUID courseId = (UUID) request.get("course_id");
    permissions.requireCoursePermission(actor, courseId, CoursePermission.GRADE_ASSIGNMENTS);
    if (!"PENDING".equals(request.get("status"))) {
      throw BusinessException.conflict("REGRADE_REQUEST_ALREADY_DECIDED", "This regrade request is no longer pending");
    }
    Object rawDecision = body.get("approved");
    if (!(rawDecision instanceof Boolean approved)) {
      throw BusinessException.badRequest("DECISION_REQUIRED", "approved must be a boolean");
    }
    String reason = RequestValues.requiredText(body, "reason", 4000);
    if (repository.decideRegrade(requestId, actor.userId(), approved, reason.trim()) != 1) {
      throw BusinessException.conflict("REGRADE_REQUEST_ALREADY_DECIDED", "This regrade request is no longer pending");
    }
    if (approved && repository.returnSubmissionForRegrade((UUID) request.get("submission_id")) != 1) {
      throw BusinessException.conflict("SUBMISSION_NO_LONGER_GRADEABLE", "Submission state changed before the regrade was approved");
    }
  }

  @Transactional(readOnly = true)
  public List<Map<String, Object>> history(AuthenticatedActor actor, UUID submissionId) {
    Map<String, Object> submission = repository.regradeSubmission(submissionId);
    if (actor.userId().equals(submission.get("learner_id"))) return repository.gradeHistory(submissionId);
    permissions.requireCoursePermission(actor, (UUID) submission.get("course_id"), CoursePermission.GRADE_ASSIGNMENTS);
    return repository.gradeHistory(submissionId);
  }
}

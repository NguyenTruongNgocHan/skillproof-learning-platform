package com.skillproof.backend.assignment.application;

import com.skillproof.backend.common.application.RequestValues;
import com.skillproof.backend.common.domain.BusinessException;
import com.skillproof.backend.course.application.CourseEnrollmentService;
import com.skillproof.backend.identity.domain.AuthenticatedActor;
import com.skillproof.backend.organization.application.PermissionService;
import com.skillproof.backend.organization.domain.CoursePermission;
import com.skillproof.backend.assignment.infrastructure.AssignmentJdbcRepository;
import com.skillproof.backend.quiz.application.AssessmentResultService;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Course-scoped grader queue and rubric evaluation. */
@Service
public class AssignmentGradingService {
  private final AssignmentJdbcRepository repository;
  private final PermissionService permissions;
  private final AssessmentResultService assessmentResults;
  private final CourseEnrollmentService enrollmentService;

  public AssignmentGradingService(AssignmentJdbcRepository repository, PermissionService permissions,
      AssessmentResultService assessmentResults, CourseEnrollmentService enrollmentService) {
    this.repository = repository;
    this.permissions = permissions;
    this.assessmentResults = assessmentResults;
    this.enrollmentService = enrollmentService;
  }

  public List<Map<String, Object>> queue(AuthenticatedActor actor, UUID courseId) {
    permissions.requireCoursePermission(actor, courseId, CoursePermission.GRADE_ASSIGNMENTS);
    return repository.gradingQueue(courseId);
  }

  public List<Map<String,Object>> assignmentSubmissions(AuthenticatedActor actor, UUID assignmentId) {
    Map<String,Object> assignment = repository.context(assignmentId);
    permissions.requireCoursePermission(actor, (UUID) assignment.get("course_id"), CoursePermission.GRADE_ASSIGNMENTS);
    return repository.assignmentSubmissions(assignmentId);
  }

  public List<Map<String,Object>> criterionGrades(AuthenticatedActor actor, UUID submissionId) {
    Map<String,Object> submission = repository.submission(submissionId);
    if (!actor.userId().equals(submission.get("learner_id"))) {
      permissions.requireCoursePermission(actor, (UUID) submission.get("course_id"), CoursePermission.GRADE_ASSIGNMENTS);
    }
    return repository.criterionGrades(submissionId);
  }

  @Transactional
  public void grade(AuthenticatedActor actor, UUID submissionId, Map<String, Object> body) {
    Map<String, Object> submission = repository.submission(submissionId);
    permissions.requireCoursePermission(actor, (UUID) submission.get("course_id"), CoursePermission.GRADE_ASSIGNMENTS);
    UUID assignmentId = (UUID) submission.get("assignment_id");
    List<Map<String, Object>> criteria = repository.criteria(assignmentId);
    double score = criteria.isEmpty() ? directScore(body) : rubricScore(submissionId, criteria, body);
    boolean passed = score >= ((Number) submission.get("pass_percent")).doubleValue();
    String feedback = RequestValues.optionalText(body, "feedback", 100000);
    if (repository.grade(submissionId, actor.userId(), score, feedback, passed) != 1) {
      throw BusinessException.conflict("SUBMISSION_NOT_GRADEABLE", "Submission is no longer awaiting grading");
    }
    repository.recordGradeEvent(submissionId, actor.userId(), score, feedback, passed);
    if ("FINAL_ASSESSMENT".equals(submission.get("context"))) {
      for (UUID attemptId : repository.assessmentAttemptsForSubmission(submissionId)) {
        assessmentResults.finalizeAttempt(attemptId);
      }
    }
    enrollmentService.evaluateCompletionForEnrollment((UUID) submission.get("enrollment_id"));
  }

  private double directScore(Map<String, Object> body) {
    return RequestValues.decimal(body, "scorePercent", BigDecimal.ZERO,
        BigDecimal.ZERO, BigDecimal.valueOf(100)).doubleValue();
  }

  private double rubricScore(UUID submissionId, List<Map<String, Object>> criteria,
      Map<String, Object> body) {
    Object rawGrades = body.get("gradingCriteria");
    if (!(rawGrades instanceof List<?> gradeRows) || gradeRows.size() != criteria.size()) {
      throw BusinessException.badRequest("RUBRIC_GRADES_REQUIRED", "Grade every rubric criterion");
    }
    Map<UUID, Double> maximumPoints = new HashMap<>();
    for (Map<String, Object> criterion : criteria) {
      maximumPoints.put((UUID) criterion.get("id"), ((Number) criterion.get("max_points")).doubleValue());
    }
    List<Map<String, Object>> savedGrades = new ArrayList<>();
    double earned = 0;
    double possible = 0;
    for (Object rawGrade : gradeRows) {
      if (!(rawGrade instanceof Map<?, ?> row)) {
        throw BusinessException.badRequest("INVALID_RUBRIC_GRADE", "Rubric grade must be an object");
      }
      UUID criterionId = parseCriterionId(row.get("criterionId"));
      double max = maximumPoints.getOrDefault(criterionId, -1d);
      if (max < 0) {
        throw BusinessException.badRequest("CRITERION_MISMATCH", "Criterion does not belong to this assignment");
      }
      double points = parseScore(row.get("score"));
      if (points < 0 || points > max) {
        throw BusinessException.badRequest("INVALID_CRITERION_SCORE", "Criterion score is outside its allowed range");
      }
      earned += points;
      possible += max;
      Map<String, Object> grade = new HashMap<>();
      grade.put("criterionId", criterionId);
      grade.put("score", points);
      grade.put("feedback", row.get("feedback"));
      savedGrades.add(grade);
    }
    if (savedGrades.stream().map(row -> row.get("criterionId")).distinct().count() != criteria.size()) {
      throw BusinessException.badRequest("DUPLICATE_CRITERION_GRADE", "Grade each criterion exactly once");
    }
    repository.replaceCriterionGrades(submissionId, savedGrades);
    return possible == 0 ? 0 : earned * 100 / possible;
  }

  private UUID parseCriterionId(Object raw) {
    try {
      return UUID.fromString(String.valueOf(raw));
    } catch (RuntimeException ex) {
      throw BusinessException.badRequest("INVALID_CRITERION_ID", "Invalid rubric criterion id");
    }
  }

  private double parseScore(Object raw) {
    try {
      return Double.parseDouble(String.valueOf(raw));
    } catch (RuntimeException ex) {
      throw BusinessException.badRequest("INVALID_CRITERION_SCORE", "Criterion score must be numeric");
    }
  }
}

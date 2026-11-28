package com.skillproof.backend.quiz.application;

import com.skillproof.backend.common.application.RequestValues;
import com.skillproof.backend.common.domain.BusinessException;
import com.skillproof.backend.identity.domain.AuthenticatedActor;
import com.skillproof.backend.organization.application.PermissionService;
import com.skillproof.backend.organization.domain.CoursePermission;
import com.skillproof.backend.quiz.infrastructure.QuizJdbcRepository;
import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Configuration and publication of course-version final assessments. */
@Service
public class AssessmentAuthoringService {
  private final QuizJdbcRepository repository;
  private final PermissionService permissions;

  public AssessmentAuthoringService(QuizJdbcRepository repository, PermissionService permissions) {
    this.repository = repository;
    this.permissions = permissions;
  }

  @Transactional
  public UUID create(AuthenticatedActor actor, UUID versionId, Map<String, Object> body) {
    UUID courseId = repository.courseId(versionId);
    permissions.requireCoursePermission(actor, courseId, CoursePermission.EDIT);
    repository.ensureEditableVersion(versionId);
    return repository.createAssessment(versionId, RequestValues.requiredText(body, "title", 200),
        percent(body, "passPercent", 70), nullableInt(body, "maxAttempts"),
        percent(body, "requiresLessonPercent", 100));
  }

  @Transactional(readOnly = true)
  public java.util.List<Map<String,Object>> list(AuthenticatedActor actor, UUID versionId) {
    permissions.requireCoursePermission(actor, repository.courseId(versionId), CoursePermission.EDIT);
    return repository.assessments(versionId);
  }

  @Transactional(readOnly = true)
  public java.util.List<Map<String,Object>> questions(AuthenticatedActor actor, UUID assessmentId) {
    Map<String,Object> assessment = repository.assessmentContext(assessmentId);
    permissions.requireCoursePermission(actor, (UUID) assessment.get("course_id"), CoursePermission.EDIT);
    return repository.assessmentQuestions(assessmentId);
  }

  @Transactional(readOnly = true)
  public java.util.List<Map<String,Object>> assignments(AuthenticatedActor actor, UUID assessmentId) {
    Map<String,Object> assessment = repository.assessmentContext(assessmentId);
    permissions.requireCoursePermission(actor, (UUID) assessment.get("course_id"), CoursePermission.EDIT);
    return repository.assessmentAssignments(assessmentId);
  }

  @Transactional
  public void addQuestion(AuthenticatedActor actor, UUID assessmentId, Map<String, Object> body) {
    Map<String, Object> assessment = editableAssessment(actor, assessmentId, CoursePermission.EDIT);
    if (repository.assessmentAssignmentCount(assessmentId) > 0) throw BusinessException.conflict("ASSESSMENT_MODE_ALREADY_WRITTEN", "Remove the written assignment before adding quiz questions");
    UUID questionVersionId = RequestValues.uuid(body, "questionVersionId", true);
    if (!repository.canUseQuestionVersion(questionVersionId, actor.userId())) {
      throw BusinessException.forbidden("QUESTION_VERSION_NOT_USABLE",
          "Question version must be approved and public or owned by you");
    }
    int position = (int) RequestValues.longValue(body, "position", 1, 1, Integer.MAX_VALUE);
    double points = RequestValues.decimal(body, "points", BigDecimal.ONE,
        BigDecimal.valueOf(.01), BigDecimal.valueOf(100000)).doubleValue();
    repository.linkAssessmentQuestion(assessmentId, questionVersionId, position, points);
  }

  @Transactional
  public void edit(AuthenticatedActor actor, UUID assessmentId, Map<String,Object> body) {
    Map<String,Object> assessment = editableAssessment(actor, assessmentId, CoursePermission.EDIT);
    repository.ensureEditableVersion((UUID) assessment.get("course_version_id"));
    Integer max = nullableInt(body, "maxAttempts");
    if (repository.updateAssessment(assessmentId, RequestValues.requiredText(body, "title", 200),
        percent(body, "passPercent", 70), max, percent(body, "requiresLessonPercent", 100)) != 1) {
      throw BusinessException.conflict("ASSESSMENT_NOT_EDITABLE", "Only a draft assessment in a draft course version may be changed");
    }
  }

  @Transactional
  public void detachQuestion(AuthenticatedActor actor, UUID assessmentId, UUID questionVersionId) {
    Map<String,Object> assessment = editableAssessment(actor, assessmentId, CoursePermission.EDIT);
    repository.ensureEditableVersion((UUID) assessment.get("course_version_id"));
    if (repository.detachAssessmentQuestion(assessmentId, questionVersionId) != 1) {
      throw BusinessException.notFound("ASSESSMENT_QUESTION_NOT_FOUND", "Question is not attached to this assessment");
    }
  }

  @Transactional
  public void delete(AuthenticatedActor actor, UUID assessmentId) {
    Map<String,Object> assessment = editableAssessment(actor, assessmentId, CoursePermission.EDIT);
    repository.ensureEditableVersion((UUID) assessment.get("course_version_id"));
    if (repository.deleteAssessment(assessmentId) != 1) throw BusinessException.conflict("ASSESSMENT_NOT_EDITABLE", "Only a draft assessment may be deleted");
  }

  @Transactional
  public void addAssignment(AuthenticatedActor actor, UUID assessmentId, Map<String, Object> body) {
    Map<String,Object> assessment = editableAssessment(actor, assessmentId, CoursePermission.EDIT);
    UUID versionId = (UUID) assessment.get("course_version_id");
    UUID assignmentId = RequestValues.uuid(body, "assignmentId", true);
    if (!repository.assignmentBelongsToVersion(assignmentId, versionId)) throw BusinessException.badRequest("ASSIGNMENT_VERSION_MISMATCH", "Final assessment assignment must belong to the same course version");
    if (!repository.assessmentQuestions(assessmentId).isEmpty()) throw BusinessException.conflict("ASSESSMENT_MODE_ALREADY_QUIZ", "Remove quiz questions before choosing a written assignment");
    int position = (int) RequestValues.longValue(body, "position", 1, 1, Integer.MAX_VALUE);
    repository.linkAssessmentAssignment(assessmentId, assignmentId, position);
  }

  @Transactional
  public void publish(AuthenticatedActor actor, UUID assessmentId) {
    Map<String, Object> assessment = editableAssessment(actor, assessmentId, CoursePermission.PUBLISH);
    repository.ensureEditableVersion((UUID) assessment.get("course_version_id"));
    repository.publishAssessment(assessmentId);
  }

  private Map<String, Object> editableAssessment(AuthenticatedActor actor, UUID assessmentId,
      CoursePermission requiredPermission) {
    Map<String, Object> assessment = repository.assessmentContext(assessmentId);
    permissions.requireCoursePermission(actor, (UUID) assessment.get("course_id"), requiredPermission);
    repository.ensureEditableAssessment(assessmentId);
    return assessment;
  }

  private double percent(Map<String, Object> body, String key, long defaultValue) {
    return RequestValues.decimal(body, key, BigDecimal.valueOf(defaultValue), BigDecimal.ZERO,
        BigDecimal.valueOf(100)).doubleValue();
  }

  private Integer nullableInt(Map<String, Object> body, String key) {
    long value = RequestValues.longValue(body, key, -1, 1, 1000);
    return value == -1 ? null : (int) value;
  }
}

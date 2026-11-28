package com.skillproof.backend.assignment.application;

import com.skillproof.backend.common.application.RequestValues;
import com.skillproof.backend.common.domain.BusinessException;
import com.skillproof.backend.identity.domain.AuthenticatedActor;
import com.skillproof.backend.organization.application.PermissionService;
import com.skillproof.backend.organization.domain.CoursePermission;
import com.skillproof.backend.assignment.infrastructure.AssignmentJdbcRepository;
import java.util.Map;
import java.util.UUID;
import java.math.BigDecimal;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Authoring and rubric configuration for course assignments. */
@Service
public class AssignmentAuthoringService {
  private final AssignmentJdbcRepository repository;
  private final PermissionService permissions;

  public AssignmentAuthoringService(AssignmentJdbcRepository repository, PermissionService permissions) {
    this.repository = repository;
    this.permissions = permissions;
  }

  @Transactional(readOnly = true)
  public java.util.List<Map<String,Object>> list(AuthenticatedActor actor, UUID versionId) {
    permissions.requireCoursePermission(actor, repository.courseId(versionId), CoursePermission.EDIT);
    return repository.assignments(versionId);
  }

  @Transactional(readOnly = true)
  public java.util.List<Map<String,Object>> rubric(AuthenticatedActor actor, UUID assignmentId) {
    Map<String,Object> assignment = repository.context(assignmentId);
    permissions.requireCoursePermission(actor, (UUID) assignment.get("course_id"), CoursePermission.EDIT);
    return repository.rubric(assignmentId);
  }

  @Transactional
  public UUID create(AuthenticatedActor actor, UUID versionId, Map<String, Object> body) {
    UUID lessonId = RequestValues.uuid(body, "lessonId", false);
    UUID courseId = repository.courseId(versionId);
    permissions.requireCoursePermission(actor, courseId, CoursePermission.EDIT);
    repository.ensureEditableVersion(versionId);
    if (lessonId != null && !repository.lessonBelongsToVersion(lessonId, versionId)) {
      throw BusinessException.badRequest("LESSON_VERSION_MISMATCH",
          "Assignment lesson must belong to this course version");
    }
    return repository.create(versionId, lessonId,
        RequestValues.requiredText(body, "title", 200),
        RequestValues.requiredText(body, "instructions", 100000),
        nullableInteger(body, "dueAfterDays"),
        (int) RequestValues.longValue(body, "maxSubmissions", 3, 1, 100),
        (int) RequestValues.longValue(body, "passPercent", 60, 0, 100),
        RequestValues.bool(body, "allowResubmission", true));
  }

  @Transactional
  public UUID addCriterion(AuthenticatedActor actor, UUID assignmentId, Map<String, Object> body) {
    Map<String, Object> assignment = repository.context(assignmentId);
    permissions.requireCoursePermission(actor, (UUID) assignment.get("course_id"), CoursePermission.EDIT);
    repository.ensureEditableAssignment(assignmentId);
    return repository.addCriterion(assignmentId,
        (int) RequestValues.longValue(body, "position", 1, 1, Integer.MAX_VALUE),
        RequestValues.requiredText(body, "criterion", 500),
        RequestValues.decimal(body,"maxPoints",BigDecimal.ONE,BigDecimal.valueOf(.01),BigDecimal.valueOf(100000)).doubleValue());
  }

  @Transactional
  public void update(AuthenticatedActor actor,UUID assignmentId,Map<String,Object> body) {
    Map<String,Object> assignment=repository.context(assignmentId);
    permissions.requireCoursePermission(actor,(UUID)assignment.get("course_id"),CoursePermission.EDIT);
    repository.ensureEditableAssignment(assignmentId);
    repository.updateAssignment(assignmentId,RequestValues.requiredText(body,"title",200),
        RequestValues.requiredText(body,"instructions",100000),nullableInteger(body,"dueAfterDays"),
        (int)RequestValues.longValue(body,"maxSubmissions",3,1,100),
        RequestValues.decimal(body,"passPercent",BigDecimal.valueOf(60),BigDecimal.ZERO,BigDecimal.valueOf(100)).doubleValue(),
        RequestValues.bool(body,"allowResubmission",true));
  }

  @Transactional
  public void delete(AuthenticatedActor actor,UUID assignmentId) {
    Map<String,Object> assignment=repository.context(assignmentId);
    permissions.requireCoursePermission(actor,(UUID)assignment.get("course_id"),CoursePermission.EDIT);
    repository.ensureEditableAssignment(assignmentId);
    if(repository.isUsedByAssessment(assignmentId))throw BusinessException.conflict("ASSIGNMENT_IN_ASSESSMENT","Remove this assignment from its assessment before deleting it");
    if(assignment.get("lesson_id")!=null&&!repository.lessonHasOtherContent(assignmentId))
      throw BusinessException.conflict("LESSON_CONTENT_REQUIRED","A lesson must retain at least one resource, quiz, or assignment");
    repository.deleteAssignment(assignmentId);
  }

  @Transactional
  public void updateCriterion(AuthenticatedActor actor,UUID assignmentId,UUID criterionId,Map<String,Object> body) {
    Map<String,Object> criterion=repository.rubricCriterion(criterionId);
    if(!assignmentId.equals(criterion.get("assignment_id")))throw BusinessException.notFound("RUBRIC_CRITERION_NOT_FOUND","Rubric criterion was not found for this assignment");
    Map<String,Object> assignment=repository.context(assignmentId);
    permissions.requireCoursePermission(actor,(UUID)assignment.get("course_id"),CoursePermission.EDIT);
    repository.ensureEditableAssignment(assignmentId);
    repository.updateCriterion(criterionId,(int)RequestValues.longValue(body,"position",1,1,Integer.MAX_VALUE),
        RequestValues.requiredText(body,"criterion",500),RequestValues.decimal(body,"maxPoints",BigDecimal.ONE,BigDecimal.valueOf(.01),BigDecimal.valueOf(100000)).doubleValue());
  }

  @Transactional
  public void deleteCriterion(AuthenticatedActor actor,UUID assignmentId,UUID criterionId) {
    Map<String,Object> criterion=repository.rubricCriterion(criterionId);
    if(!assignmentId.equals(criterion.get("assignment_id")))throw BusinessException.notFound("RUBRIC_CRITERION_NOT_FOUND","Rubric criterion was not found for this assignment");
    Map<String,Object> assignment=repository.context(assignmentId);
    permissions.requireCoursePermission(actor,(UUID)assignment.get("course_id"),CoursePermission.EDIT);
    repository.ensureEditableAssignment(assignmentId);
    repository.deleteCriterion(criterionId);
  }

  private Integer nullableInteger(Map<String, Object> body, String key) {
    long value = RequestValues.longValue(body, key, -1, 1, Integer.MAX_VALUE);
    return value == -1 ? null : (int) value;
  }
}

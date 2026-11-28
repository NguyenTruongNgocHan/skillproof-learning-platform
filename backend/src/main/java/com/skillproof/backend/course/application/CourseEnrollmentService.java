package com.skillproof.backend.course.application;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.skillproof.backend.common.domain.BusinessException;
import com.skillproof.backend.course.infrastructure.CourseJdbcRepository;
import com.skillproof.backend.identity.domain.AuthenticatedActor;
import com.skillproof.backend.identity.domain.UserRole;
import com.skillproof.backend.course.contract.CourseCompletionReward;
import com.skillproof.backend.organization.application.PermissionService;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Learner enrollment, lesson progress, and completion evaluation use cases. */
@Service
public class CourseEnrollmentService {
  private final CourseJdbcRepository repository;
  private final PermissionService permissions;
  private final ObjectMapper mapper;
  private final CourseCompletionReward completionReward;

  public CourseEnrollmentService(CourseJdbcRepository repository, PermissionService permissions,
      ObjectMapper mapper, CourseCompletionReward completionReward) {
    this.repository = repository;
    this.permissions = permissions;
    this.mapper = mapper;
    this.completionReward = completionReward;
  }

  @Transactional
  public UUID enroll(AuthenticatedActor actor, UUID courseId, UUID versionId) {
    if (actor.role() != UserRole.LEARNER && actor.role() != UserRole.ORGANIZER) throw BusinessException.forbidden("LEARNER_CAPABILITY_REQUIRED", "This account cannot enroll in courses");
    Map<String, Object> offer = repository.enrollmentOffer(versionId);
    if (!courseId.equals(offer.get("course_id")) || !"PUBLISHED".equals(offer.get("course_status")) || !"PUBLISHED".equals(offer.get("version_status"))) {
      throw BusinessException.notFound("COURSE_VERSION_NOT_AVAILABLE", "Published course version not found");
    }
    if (!Boolean.TRUE.equals(offer.get("sale_active"))) throw BusinessException.conflict("COURSE_ENROLLMENT_CLOSED", "Course enrollment is closed");
    Instant now = Instant.now();
    Instant opens = asInstant(offer.get("enrollment_open_at"));
    Instant closes = asInstant(offer.get("enrollment_close_at"));
    if ((opens != null && now.isBefore(opens)) || (closes != null && !now.isBefore(closes))) {
      throw BusinessException.conflict("ENROLLMENT_WINDOW_CLOSED", "Course enrollment is outside its sale window");
    }
    String mode = String.valueOf(offer.get("access_mode"));
    if ("RESTRICTED".equals(mode) && !repository.hasApprovedAccessRequest(actor.userId(), versionId)) {
      throw BusinessException.forbidden("ACCESS_APPROVAL_REQUIRED", "An approved access request is required");
    }
    if ("INVITE_ONLY".equals(mode) && !repository.hasAcceptedInvitation(actor.userId(), versionId)) {
      throw BusinessException.forbidden("INVITATION_REQUIRED", "An accepted invitation is required");
    }
    if (((Number) offer.get("learning_price_minor")).longValue() > 0) {
      throw BusinessException.badRequest("PAYMENT_REQUIRED", "Use checkout for paid courses");
    }
    return repository.enroll(actor.userId(), courseId, versionId);
  }

  public List<Map<String, Object>> mine(AuthenticatedActor actor) { return repository.enrollments(actor.userId()); }

  @Transactional(readOnly = true)
  public List<Map<String,Object>> roster(AuthenticatedActor actor, UUID courseId, int limit, int offset) {
    permissions.requireCourseAnalytics(actor, courseId);
    return repository.courseEnrollments(courseId, Math.min(100, Math.max(1, limit)), Math.max(0, offset));
  }

  @Transactional(readOnly = true)
  public Map<String,Object> learningHistory(AuthenticatedActor actor,UUID enrollmentId) {
    if(actor==null||actor.status()!=com.skillproof.backend.identity.domain.AccountStatus.ACTIVE)
      throw BusinessException.unauthorized("AUTHENTICATION_REQUIRED","An active account is required");
    if(actor.role()!=UserRole.LEARNER&&actor.role()!=UserRole.ORGANIZER&&actor.role()!=UserRole.ADMIN)
      throw BusinessException.forbidden("LEARNER_HISTORY_ACCESS_REQUIRED","Only learning accounts and administrators may view learning history");
    Map<String,Object> enrollment=repository.enrollment(enrollmentId);
    permissions.requireLearnerOrSelf(actor,(UUID)enrollment.get("learner_id"));
    Map<String,Object> result=new java.util.LinkedHashMap<>();
    result.put("enrollment",enrollment);
    result.put("progress",repository.progress(enrollmentId));
    result.put("lessons",repository.lessonProgressHistory(enrollmentId));
    result.put("completionEvaluations",repository.completionHistory(enrollmentId));
    return result;
  }

  @Transactional
  public void updateProgress(AuthenticatedActor actor, UUID enrollmentId, UUID lessonId, String status) {
    Map<String, Object> enrollment = repository.enrollment(enrollmentId);
    if (!actor.userId().equals(enrollment.get("learner_id"))) throw BusinessException.forbidden("ENROLLMENT_OWNER_REQUIRED", "Enrollment belongs to another learner");
    if (!List.of("IN_PROGRESS", "COMPLETED").contains(status)) throw BusinessException.badRequest("INVALID_PROGRESS_STATUS", "Status must be IN_PROGRESS or COMPLETED");
    if ("COMPLETED".equals(status) && !repository.lessonRequirementsPassed(enrollmentId, lessonId)) {
      throw BusinessException.conflict("LESSON_REQUIREMENTS_NOT_MET", "Pass every quiz and assignment in this lesson before marking it complete");
    }
    repository.setLessonProgress(enrollmentId, lessonId, status);
    evaluateCompletion(enrollmentId, enrollment);
  }

  @Transactional
  public Map<String, Object> evaluateCompletion(AuthenticatedActor actor, UUID enrollmentId) {
    Map<String, Object> enrollment = repository.enrollment(enrollmentId);
    permissions.requireLearnerOrSelf(actor, (UUID) enrollment.get("learner_id"));
    return evaluateCompletion(enrollmentId, enrollment);
  }

  /** Re-evaluate from authoritative database state after a quiz result or grade is recorded. */
  @Transactional
  public Map<String, Object> evaluateCompletionForEnrollment(UUID enrollmentId) {
    Map<String, Object> enrollment = repository.enrollment(enrollmentId);
    return evaluateCompletion(enrollmentId, enrollment);
  }

  private Map<String, Object> evaluateCompletion(UUID enrollmentId, Map<String, Object> enrollment) {
    Map<String, Object> progress = repository.progress(enrollmentId);
    double percent = ((Number) progress.get("progress_percent")).doubleValue();
    Map<String, Object> version = repository.getVersion((UUID) enrollment.get("course_version_id"));
    Map<String,Object> requirements=repository.completionRequirements(enrollmentId);
    boolean requiredContentComplete=count(requirements,"required_lessons")==count(requirements,"completed_required_lessons")
        &&count(requirements,"required_quizzes")==count(requirements,"passed_required_quizzes")
        &&count(requirements,"required_assignments")==count(requirements,"passed_required_assignments")
        &&count(requirements,"final_assessments")==count(requirements,"passed_final_assessments");
    Object learningDeadline=progress.get("learning_deadline_at");
    boolean beforeLearningDeadline=learningDeadline==null||!Instant.now().isAfter(asInstant(learningDeadline));
    boolean openEnrollment = List.of("ACTIVE", "COMPLETED").contains(enrollment.get("status"));
    boolean complete = openEnrollment && requiredContentComplete && beforeLearningDeadline
        && percent >= ((Number) version.get("completion_min_lesson_percent")).doubleValue();
    String snapshot;
    Map<String,Object> evidence=new java.util.LinkedHashMap<>();evidence.put("progress",progress);evidence.put("requirements",requirements);evidence.put("requiredContentComplete",requiredContentComplete);evidence.put("beforeLearningDeadline",beforeLearningDeadline);
    try { snapshot = mapper.writeValueAsString(evidence); }
    catch (Exception ex) { throw new IllegalStateException("Could not serialize completion snapshot", ex); }
    UUID evaluation = repository.evaluateCompletion(enrollmentId, complete ? "COMPLETED" : "NOT_COMPLETED", snapshot);
    if (complete) {
      if (repository.markEnrollmentCompleted(enrollmentId) == 1) {
        completionReward.award((UUID) enrollment.get("learner_id"), enrollmentId, Instant.now());
      }
    }
    return Map.of("evaluationId", evaluation, "status", complete ? "COMPLETED" : "NOT_COMPLETED", "progress", progress,"requirements",requirements,"requiredContentComplete",requiredContentComplete,"beforeLearningDeadline",beforeLearningDeadline,"openEnrollment",openEnrollment);
  }

  private long count(Map<String,Object> values,String key){Object value=values.get(key);return value instanceof Number number?number.longValue():0;}

  private Instant asInstant(Object value) {
    if (value == null) return null;
    if (value instanceof Instant instant) return instant;
    if (value instanceof java.sql.Timestamp timestamp) return timestamp.toInstant();
    if (value instanceof java.time.OffsetDateTime dateTime) return dateTime.toInstant();
    throw BusinessException.badRequest("INVALID_SALE_WINDOW", "Sale window timestamp could not be interpreted");
  }
}

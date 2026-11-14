package com.skillproof.backend.course.application;

import com.skillproof.backend.common.exception.NotFoundException;
import com.skillproof.backend.course.infrastructure.CourseEnrollmentRepository;
import com.skillproof.backend.course.infrastructure.CourseResourceContextRepository;
import com.skillproof.backend.course.infrastructure.EnrollmentEntity;
import com.skillproof.backend.course.infrastructure.ResourceProgressEntity;
import com.skillproof.backend.course.infrastructure.ResourceProgressJpaRepository;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.jdbc.core.JdbcTemplate;

@Service
public class CourseProgressService {
  @org.springframework.beans.factory.annotation.Autowired
  private com.skillproof.backend.analytics.contract.LearningSignalJournal signals;

  @org.springframework.beans.factory.annotation.Autowired
  private com.skillproof.backend.analytics.contract.MarketingJournal marketing;

  private final CourseEnrollmentRepository enrollments;
  private final CourseResourceContextRepository resources;
  private final ResourceProgressJpaRepository progress;
  private final CourseAccess access;
  private final CompletionEvidenceService evidence;
  private final com.skillproof.backend.quiz.contract.QuizCompletionEvidenceQuery assessments;

  public CourseProgressService(
      CourseEnrollmentRepository e,
      CourseResourceContextRepository r,
      ResourceProgressJpaRepository p,
      CourseAccess a,
      CompletionEvidenceService c,
      com.skillproof.backend.quiz.contract.QuizCompletionEvidenceQuery assessments,
      CourseEnrollmentService enrollmentService) {
    enrollments = e;
    resources = r;
    progress = p;
    access = a;
    evidence = c;
    this.assessments = assessments;
    this.enrollmentService = enrollmentService;
  }

  private final CourseEnrollmentService enrollmentService;

  @org.springframework.beans.factory.annotation.Autowired
  private com.skillproof.backend.course.infrastructure.CompletionPolicyJpaRepository policies;

  @org.springframework.beans.factory.annotation.Autowired
  private com.skillproof.backend.assignment.contract.AssignmentEvidenceQuery assignments;

  @org.springframework.beans.factory.annotation.Autowired
  private com.skillproof.backend.course.contract.LessonEvidenceQuery lessons;

  @org.springframework.beans.factory.annotation.Autowired
  private JdbcTemplate jdbc;

  private EnrollmentEntity enrollmentEntity(UUID l, UUID id) {
    access.learner(l);
    return enrollments
        .findByIdAndLearnerId(id, l)
        .orElseThrow(() -> new NotFoundException("COURSE_NOT_FOUND", "Enrollment not found"));
  }

  @org.springframework.beans.factory.annotation.Autowired private CourseContentQueryService content;

  @Transactional(readOnly = true)
  public Map<String, Object> course(UUID learner, UUID id) {
    return Map.of(
        "enrollment",
        enrollmentService.enrollment(learner, id),
        "progress",
        progress(learner, id),
        "modules",
        content.enrolled(learner, id));
  }

  public Map<String, Object> progress(UUID learner, UUID id) {
    enrollmentService.enrollment(learner, id);
    var e = enrollmentEntity(learner, id);
    var policy = policies.findById(e.getVersionId()).orElseThrow();
    long allResources = resources.countForCompletionByVersionId(e.getVersionId(), true);
    long allCompletedResources = resources.countCompletedForCompletionByVersionId(
        id, e.getVersionId(), true);
    long completionResources = resources.countForCompletionByVersionId(
        e.getVersionId(), policy.isRequireAllResources());
    long completedCompletionResources = resources.countCompletedForCompletionByVersionId(
        id, e.getVersionId(), policy.isRequireAllResources());
    var quiz = assessments.evidence(e.getVersionId(), id);
    var assignment = assignments.evidence(e.getVersionId(), id);
    var lesson = lessons.evidence(e.getVersionId(), id);
    long requiredItems = completionResources + quiz.requiredOfficialAssessments()
        + assignment.required() + lesson.required();
    long completedItems = completedCompletionResources + quiz.passedOfficialAssessments()
        + assignment.passed() + lesson.completed();
    int percent = requiredItems == 0
        ? ("COMPLETED".equals(e.getStatus()) ? 100 : 0)
        : (int) Math.floor(100.0 * Math.min(completedItems, requiredItems) / requiredItems);
    long activeSeconds = jdbc.queryForObject(
        "select coalesce(sum(active_seconds), 0) from learning_activity_session where enrollment_id = ?",
        Long.class, id);
    return Map.ofEntries(
        Map.entry("totalResources", allResources),
        Map.entry("completedResources", allCompletedResources),
        Map.entry("resourcesRequiredForCompletion", completionResources),
        Map.entry("resourcesCompletedForCompletion", completedCompletionResources),
        Map.entry("officialAssessments", quiz.requiredOfficialAssessments()),
        Map.entry("passedAssessments", quiz.passedOfficialAssessments()),
        Map.entry("requiredAssignments", assignment.required()),
        Map.entry("passedAssignments", assignment.passed()),
        Map.entry("requiredLessons", lesson.required()),
        Map.entry("completedLessons", lesson.completed()),
        Map.entry("requiredItems", requiredItems),
        Map.entry("completedRequiredItems", completedItems),
        Map.entry("progressPercent", percent),
        Map.entry("activeLearningSeconds", activeSeconds),
        Map.entry("completed", "COMPLETED".equals(e.getStatus())));
  }

  @Transactional
  public Map<String, Object> complete(UUID learner, UUID enrollmentId, UUID resource) {
    enrollmentService.enrollment(learner, enrollmentId);
    var e =
        enrollments
            .findForUpdate(enrollmentId, learner)
            .orElseThrow(
                () -> new NotFoundException("ENROLLMENT_NOT_FOUND", "Enrollment not found"));
    var context = resources.findResourceContext(resource);
    if (context.isEmpty() || !context.get().getVersionId().equals(e.getVersionId())) {
      throw new NotFoundException(
          "RESOURCE_NOT_IN_ENROLLMENT", "Resource does not belong to this enrollment");
    }
    var progressId =
        new com.skillproof.backend.course.infrastructure.ResourceProgressId(enrollmentId, resource);
    if (!progress.existsById(progressId)) {
      progress.saveAndFlush(new ResourceProgressEntity(enrollmentId, resource, Instant.now()));
    }
    marketing.conversion(learner, e.getVersionId(), "LEARNING", enrollmentId);
    signals.record(
        learner,
        e.getVersionId(),
        "RESOURCE_COMPLETED",
        resource,
        Map.of("enrollmentId", enrollmentId));
    evidence.evaluate(enrollmentId, 0, 0);
    return progress(learner, enrollmentId);
  }

  public void evaluate(UUID id, int required, int passed) {
    evidence.evaluate(id, required, passed);
  }
}

package com.skillproof.backend.course.application;

import com.skillproof.backend.motivation.MotivationService;
import com.skillproof.backend.common.exception.NotFoundException;
import com.skillproof.backend.course.contract.CompletionEvidenceQuery;
import java.time.Instant;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

@Service
public class CompletionEvidenceService implements CompletionEvidenceQuery {
  private final MotivationService motivation;
  @org.springframework.beans.factory.annotation.Autowired
  private com.skillproof.backend.analytics.contract.LearningSignalJournal signals;

  @org.springframework.beans.factory.annotation.Autowired
  private com.skillproof.backend.analytics.contract.MarketingJournal marketing;

  private final com.skillproof.backend.assignment.contract.AssignmentEvidenceQuery assignments;
  private final com.skillproof.backend.course.contract.LessonEvidenceQuery lessons;
  private final CompletionEvidenceStore evidenceStore;
  private final ObjectMapper json;
  private final com.skillproof.backend.quiz.contract.QuizCompletionEvidenceQuery assessments;

  public CompletionEvidenceService(
      CompletionEvidenceStore evidenceStore,
      ObjectMapper json,
      com.skillproof.backend.quiz.contract.QuizCompletionEvidenceQuery assessments,
      com.skillproof.backend.assignment.contract.AssignmentEvidenceQuery assignments,
      com.skillproof.backend.course.contract.LessonEvidenceQuery lessons,
      MotivationService motivation) {
    this.evidenceStore = evidenceStore;
    this.json = json;
    this.assessments = assessments;
    this.assignments = assignments;
    this.lessons = lessons;
    this.motivation = motivation;
  }

  @Override
  @Transactional
  public Evidence evaluate(UUID enrollmentId, int required, int passed) {
    CompletionEvidenceStore.Enrollment enrollment = evidenceStore.lockEnrollment(enrollmentId);
    UUID versionId = enrollment.versionId();
    var assessmentEvidence = assessments.evidence(versionId, enrollmentId);
    required = assessmentEvidence.requiredOfficialAssessments();
    passed = assessmentEvidence.passedOfficialAssessments();
    CompletionEvidenceStore.Policy policy = evidenceStore.policy(versionId);
    int total = Math.toIntExact(
        evidenceStore.resourceCount(versionId, policy.requireAllResources()));
    int completed = Math.toIntExact(
        evidenceStore.completedResourceCount(
            enrollmentId, versionId, policy.requireAllResources()));

    var assignmentEvidence = assignments.evidence(versionId, enrollmentId);
    var lessonEvidence = lessons.evidence(versionId, enrollmentId);
    boolean done =
        com.skillproof.backend.course.domain.CompletionRules.completed(
            true,
            policy.requireOfficialAssessments(),
            total,
            completed,
            required,
            passed,
            assignmentEvidence.required(),
            assignmentEvidence.passed(),
            lessonEvidence.required(),
            lessonEvidence.completed());
    if (done) {
      evidenceStore.markCompleted(enrollmentId, Instant.now());
      motivation.courseCompleted(enrollment.learnerId(), enrollmentId);
      marketing.conversion(enrollment.learnerId(), versionId, "COMPLETION", enrollmentId);
      signals.record(
          enrollment.learnerId(), versionId, "COURSE_COMPLETED", enrollmentId, java.util.Map.of());
    }

    UUID evaluationId = UUID.randomUUID();
    Evidence evidence =
        new Evidence(
            evaluationId,
            enrollmentId,
            enrollment.learnerId(),
            versionId,
            policy.id(),
            total,
            completed,
            required,
            passed,
            assignmentEvidence.required(),
            assignmentEvidence.passed(),
            lessonEvidence.required(),
            lessonEvidence.completed(),
            done);
    try {
      evidenceStore.record(
          evaluationId,
          enrollmentId,
          versionId,
          done ? "COMPLETED" : "NOT_COMPLETED",
          json.writeValueAsString(evidence),
          Instant.now());
    } catch (JacksonException ex) {
      throw new IllegalStateException("Cannot serialize completion evidence", ex);
    }
    return evidence;
  }

  @Override
  @Transactional
  public Evidence readForLearner(UUID enrollmentId, UUID learnerId) {
    if (!evidenceStore.belongsToLearner(enrollmentId, learnerId)) {
      throw new NotFoundException("ENROLLMENT_NOT_FOUND", "Enrollment not found");
    }
    // Re-evaluate under the enrollment lock; historical snapshots are audit evidence.
    return evaluate(enrollmentId, 0, 0);
  }
}

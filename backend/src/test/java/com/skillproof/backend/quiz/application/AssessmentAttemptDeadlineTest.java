package com.skillproof.backend.quiz.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.skillproof.backend.common.domain.BusinessException;
import com.skillproof.backend.course.application.CourseEnrollmentService;
import com.skillproof.backend.identity.domain.AccountStatus;
import com.skillproof.backend.identity.domain.AuthenticatedActor;
import com.skillproof.backend.identity.domain.UserRole;
import com.skillproof.backend.quiz.infrastructure.QuizJdbcRepository;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class AssessmentAttemptDeadlineTest {
  private final QuizJdbcRepository repository = mock(QuizJdbcRepository.class);
  private final AssessmentResultService results = mock(AssessmentResultService.class);
  private final CourseEnrollmentService enrollments = mock(CourseEnrollmentService.class);
  private final AssessmentAttemptService service =
      new AssessmentAttemptService(repository, results, enrollments);

  @Test
  void certificationDeadlineDoesNotBlockAssessmentWhileLearningDeadlineIsOpen() {
    UUID learnerId = UUID.randomUUID();
    UUID attemptId = UUID.randomUUID();
    UUID questionVersionId = UUID.randomUUID();
    AuthenticatedActor learner = actor(learnerId);
    when(repository.attemptOwner(attemptId, true)).thenReturn(learnerId);
    when(repository.assessmentAttemptDeadlineState(attemptId)).thenReturn(Map.of(
        "enrollment_status", "ACTIVE",
        "learning_deadline_at", Timestamp.from(Instant.now().plusSeconds(3600)),
        "certification_deadline_at", Timestamp.from(Instant.now().minusSeconds(3600))));

    service.answer(learner, attemptId,
        Map.of("questionVersionId", questionVersionId.toString(), "selectedOptionIds", List.of()));

    verify(repository).ensureAttemptOpen(attemptId, true);
    verify(repository).answerAssessment(attemptId, questionVersionId, List.of());
  }

  @Test
  void learningDeadlineStillBlocksAssessmentAnswers() {
    UUID learnerId = UUID.randomUUID();
    UUID attemptId = UUID.randomUUID();
    AuthenticatedActor learner = actor(learnerId);
    when(repository.attemptOwner(attemptId, true)).thenReturn(learnerId);
    when(repository.assessmentAttemptDeadlineState(attemptId)).thenReturn(Map.of(
        "enrollment_status", "ACTIVE",
        "learning_deadline_at", Timestamp.from(Instant.now().minusSeconds(3600)),
        "certification_deadline_at", Timestamp.from(Instant.now().plusSeconds(3600))));

    BusinessException error = assertThrows(BusinessException.class,
        () -> service.answer(learner, attemptId,
            Map.of("questionVersionId", UUID.randomUUID().toString(), "selectedOptionIds", List.of())));

    assertEquals("LEARNING_DEADLINE_PASSED", error.code());
  }

  private AuthenticatedActor actor(UUID id) {
    return new AuthenticatedActor(id, null, "learner@example.test", UserRole.LEARNER,
        AccountStatus.ACTIVE);
  }
}

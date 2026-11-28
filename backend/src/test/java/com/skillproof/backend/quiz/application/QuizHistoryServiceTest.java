package com.skillproof.backend.quiz.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.skillproof.backend.common.domain.BusinessException;
import com.skillproof.backend.identity.domain.AccountStatus;
import com.skillproof.backend.identity.domain.AuthenticatedActor;
import com.skillproof.backend.identity.domain.UserRole;
import com.skillproof.backend.quiz.infrastructure.QuizHistoryJdbcRepository;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class QuizHistoryServiceTest {
  private final QuizHistoryJdbcRepository repository = mock(QuizHistoryJdbcRepository.class);
  private final QuizHistoryService service = new QuizHistoryService(repository);

  @Test
  void learnerCanReadOwnAssessmentHistory() {
    UUID user = UUID.randomUUID();
    UUID enrollment = UUID.randomUUID();
    var actor = actor(user, UserRole.LEARNER);
    when(repository.enrollmentLearner(enrollment)).thenReturn(user);
    when(repository.assessmentAttempts(enrollment)).thenReturn(List.of(Map.of("attempt_no", 1)));

    var history = service.assessmentAttempts(actor, enrollment);

    assertEquals(1, history.size());
    verify(repository).assessmentAttempts(enrollment);
  }

  @Test
  void learnerCannotReadAnotherLearnersAssessmentHistory() {
    UUID enrollment = UUID.randomUUID();
    when(repository.enrollmentLearner(enrollment)).thenReturn(UUID.randomUUID());

    BusinessException error = assertThrows(BusinessException.class,
        () -> service.lessonQuizAttempts(actor(UUID.randomUUID(), UserRole.LEARNER), enrollment));

    assertEquals("ENROLLMENT_OWNER_REQUIRED", error.code());
  }

  @Test
  void adminMayReadHistoryWithoutChangingTheEnrollmentOwner() {
    UUID enrollment = UUID.randomUUID();
    when(repository.enrollmentLearner(enrollment)).thenReturn(UUID.randomUUID());
    when(repository.lessonQuizAttempts(enrollment)).thenReturn(List.of());

    assertEquals(List.of(), service.lessonQuizAttempts(actor(UUID.randomUUID(), UserRole.ADMIN), enrollment));
    verify(repository).lessonQuizAttempts(enrollment);
  }

  private AuthenticatedActor actor(UUID id, UserRole role) {
    return new AuthenticatedActor(id, null, "user@example.test", role, AccountStatus.ACTIVE);
  }
}

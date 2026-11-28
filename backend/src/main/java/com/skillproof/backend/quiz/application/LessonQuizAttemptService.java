package com.skillproof.backend.quiz.application;

import com.skillproof.backend.common.application.RequestValues;
import com.skillproof.backend.common.domain.BusinessException;
import com.skillproof.backend.identity.domain.AuthenticatedActor;
import com.skillproof.backend.course.application.CourseEnrollmentService;
import com.skillproof.backend.quiz.infrastructure.QuizJdbcRepository;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Learner attempt lifecycle for lesson quizzes. */
@Service
public class LessonQuizAttemptService {
  private final QuizJdbcRepository repository;
  private final CourseEnrollmentService enrollmentService;

  public LessonQuizAttemptService(QuizJdbcRepository repository, CourseEnrollmentService enrollmentService) {
    this.repository = repository;
    this.enrollmentService = enrollmentService;
  }

  @Transactional
  public UUID start(AuthenticatedActor actor, UUID quizId, UUID enrollmentId) {
    repository.ensureLessonAttemptAllowed(quizId, enrollmentId, actor.userId());
    return repository.startLessonAttempt(quizId, enrollmentId, actor.userId());
  }

  @Transactional
  public void answer(AuthenticatedActor actor, UUID attemptId, java.util.Map<String, Object> body) {
    requireOwner(actor, attemptId);
    repository.ensureAttemptOpen(attemptId, false);
    repository.answerLesson(attemptId, RequestValues.uuid(body, "questionVersionId", true),
        uuidList(body.get("selectedOptionIds")));
  }

  @Transactional
  public double submit(AuthenticatedActor actor, UUID attemptId) {
    requireOwner(actor, attemptId);
    repository.ensureAttemptOpen(attemptId, false);
    double score = repository.submitLesson(attemptId);
    enrollmentService.evaluateCompletionForEnrollment(repository.lessonAttemptEnrollment(attemptId));
    return score;
  }

  private void requireOwner(AuthenticatedActor actor, UUID attemptId) {
    if (!actor.userId().equals(repository.attemptOwner(attemptId, false))) {
      throw BusinessException.forbidden("ATTEMPT_OWNER_REQUIRED", "Attempt belongs to another learner");
    }
  }

  private List<UUID> uuidList(Object raw) {
    if (!(raw instanceof List<?> values)) {
      throw BusinessException.badRequest("OPTIONS_REQUIRED", "selectedOptionIds must be an array");
    }
    List<UUID> ids = new ArrayList<>();
    try {
      for (Object value : values) ids.add(UUID.fromString(String.valueOf(value)));
    } catch (RuntimeException ex) {
      throw BusinessException.badRequest("INVALID_OPTION_ID", "selectedOptionIds must contain UUID values");
    }
    return ids;
  }
}

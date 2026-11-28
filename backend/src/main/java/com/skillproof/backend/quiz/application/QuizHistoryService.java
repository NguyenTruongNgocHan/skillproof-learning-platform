package com.skillproof.backend.quiz.application;

import com.skillproof.backend.common.domain.BusinessException;
import com.skillproof.backend.identity.domain.AccountStatus;
import com.skillproof.backend.identity.domain.AuthenticatedActor;
import com.skillproof.backend.identity.domain.UserRole;
import com.skillproof.backend.quiz.infrastructure.QuizHistoryJdbcRepository;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Authorizes and assembles read-only learning-attempt history. */
@Service
public class QuizHistoryService {
  private final QuizHistoryJdbcRepository repository;

  public QuizHistoryService(QuizHistoryJdbcRepository repository) {
    this.repository = repository;
  }

  @Transactional(readOnly = true)
  public List<Map<String,Object>> assessmentAttempts(AuthenticatedActor actor,UUID enrollmentId) {
    authorize(actor,enrollmentId);
    return repository.assessmentAttempts(enrollmentId);
  }

  @Transactional(readOnly = true)
  public List<Map<String,Object>> lessonQuizAttempts(AuthenticatedActor actor,UUID enrollmentId) {
    authorize(actor,enrollmentId);
    return repository.lessonQuizAttempts(enrollmentId);
  }

  private void authorize(AuthenticatedActor actor,UUID enrollmentId) {
    if(actor==null||actor.status()!=AccountStatus.ACTIVE)throw BusinessException.unauthorized("AUTHENTICATION_REQUIRED","An active account is required");
    if(actor.role()!=UserRole.LEARNER&&actor.role()!=UserRole.ORGANIZER&&actor.role()!=UserRole.ADMIN)throw BusinessException.forbidden("LEARNER_HISTORY_ACCESS_REQUIRED","Only learning accounts and administrators may view quiz history");
    UUID learner;
    try { learner=repository.enrollmentLearner(enrollmentId); }
    catch(org.springframework.dao.EmptyResultDataAccessException exception) {
      throw BusinessException.notFound("ENROLLMENT_NOT_FOUND","Enrollment was not found");
    }
    if(actor.role()!=UserRole.ADMIN&&!actor.userId().equals(learner)) {
      throw BusinessException.forbidden("ENROLLMENT_OWNER_REQUIRED","Only the learner can view this learning history");
    }
  }
}

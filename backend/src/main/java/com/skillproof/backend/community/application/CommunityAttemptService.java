package com.skillproof.backend.community.application;

import com.skillproof.backend.common.application.RequestValues;
import com.skillproof.backend.common.domain.BusinessException;
import com.skillproof.backend.community.infrastructure.CommunityJdbcRepository;
import com.skillproof.backend.identity.domain.AuthenticatedActor;
import com.skillproof.backend.identity.domain.UserRole;
import com.skillproof.backend.identity.application.LearningAccountPolicy;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Learner attempts and answer submission for community practice content. */
@Service
public class CommunityAttemptService {
  private final CommunityJdbcRepository repository;
  private final CommunityAccessPolicy access;

  public CommunityAttemptService(CommunityJdbcRepository repository, CommunityAccessPolicy access) {
    this.repository = repository;
    this.access = access;
  }

  @Transactional
  public UUID start(AuthenticatedActor actor, UUID contentId) {
    LearningAccountPolicy.requireLearningCapability(actor);
    access.requireCanInteract(actor, contentId);
    Map<String, Object> content = repository.context(contentId);
    UUID revisionId = repository.latestApprovedRevision(contentId);
    if ("QUIZ".equals(content.get("content_type")) && repository.questionCount(revisionId) == 0) {
      throw BusinessException.conflict("QUIZ_HAS_NO_QUESTIONS", "Quiz has no approved questions");
    }
    return repository.startAttempt(contentId, revisionId, actor.userId());
  }

  @Transactional
  public void answer(AuthenticatedActor actor, UUID attemptId, Map<String, Object> body) {
    requireAttemptOwner(actor, attemptId);
    if (!repository.attemptOpen(attemptId)) {
      throw BusinessException.conflict("ATTEMPT_CLOSED", "Attempt is already submitted");
    }
    UUID questionVersionId = RequestValues.uuid(body, "questionVersionId", true);
    if (!repository.attemptHasQuestion(attemptId, questionVersionId)) {
      throw BusinessException.badRequest("QUESTION_NOT_IN_REVISION", "Question is not in this content revision");
    }
    List<UUID> selected = uuidList(body.get("selectedOptionIds"));
    for (UUID optionId : selected) {
      if (!repository.optionBelongs(questionVersionId, optionId)) {
        throw BusinessException.badRequest("OPTION_NOT_IN_QUESTION", "Option is not part of this question");
      }
    }
    boolean correct = new HashSet<>(selected).equals(new HashSet<>(repository.correct(questionVersionId)));
    repository.answer(attemptId, questionVersionId, selected, correct);
  }

  @Transactional
  public double submit(AuthenticatedActor actor, UUID attemptId) {
    requireAttemptOwner(actor, attemptId);
    if (!repository.attemptOpen(attemptId)) {
      throw BusinessException.conflict("ATTEMPT_CLOSED", "Attempt is already submitted");
    }
    return repository.submitAttempt(attemptId);
  }

  private void requireAttemptOwner(AuthenticatedActor actor, UUID attemptId) {
    if (!actor.userId().equals(repository.attemptOwner(attemptId))) {
      throw BusinessException.forbidden("ATTEMPT_OWNER_REQUIRED", "Attempt belongs to another learner");
    }
  }

  private List<UUID> uuidList(Object raw) {
    if (!(raw instanceof List<?> values)) {
      throw BusinessException.badRequest("OPTIONS_REQUIRED", "selectedOptionIds must be an array");
    }
    try {
      return values.stream().map(value -> UUID.fromString(String.valueOf(value))).toList();
    } catch (RuntimeException ex) {
      throw BusinessException.badRequest("INVALID_OPTION_ID", "Invalid option UUID");
    }
  }
}

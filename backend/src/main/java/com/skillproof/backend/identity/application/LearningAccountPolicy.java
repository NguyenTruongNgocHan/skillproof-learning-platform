package com.skillproof.backend.identity.application;

import com.skillproof.backend.common.domain.BusinessException;
import com.skillproof.backend.identity.domain.AuthenticatedActor;
import com.skillproof.backend.identity.domain.UserRole;

/** Shared learner capability for learner accounts and organizer accounts that also study. */
public final class LearningAccountPolicy {
  private LearningAccountPolicy() {}

  public static boolean canLearn(AuthenticatedActor actor) {
    return actor != null && (actor.role() == UserRole.LEARNER || actor.role() == UserRole.ORGANIZER);
  }

  public static void requireLearningCapability(AuthenticatedActor actor) {
    if (!canLearn(actor)) {
      throw BusinessException.forbidden("LEARNER_CAPABILITY_REQUIRED", "This account cannot use learner features");
    }
  }
}

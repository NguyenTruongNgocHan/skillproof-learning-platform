package com.skillproof.backend.course.contract;

import java.time.Instant;
import java.util.UUID;

/** Cross-module port for awarding motivation points when a learner completes a course. */
public interface CourseCompletionReward {
  void award(UUID learnerId, UUID enrollmentId, Instant occurredAt);
}

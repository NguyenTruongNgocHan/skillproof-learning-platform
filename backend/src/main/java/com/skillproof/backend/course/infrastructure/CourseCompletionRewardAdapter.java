package com.skillproof.backend.course.infrastructure;

import com.skillproof.backend.course.contract.CourseCompletionReward;
import com.skillproof.backend.motivation.application.MotivationService;
import com.skillproof.backend.motivation.domain.MotivationEventType;
import java.time.Instant;
import java.util.UUID;
import org.springframework.stereotype.Component;

/** Adapts course completion to the motivation module without coupling its use case service. */
@Component
public class CourseCompletionRewardAdapter implements CourseCompletionReward {
  private final MotivationService motivation;
  public CourseCompletionRewardAdapter(MotivationService motivation) { this.motivation = motivation; }
  @Override
  public void award(UUID learnerId, UUID enrollmentId, Instant occurredAt) {
    motivation.awardForEvent(learnerId, MotivationEventType.COURSE_COMPLETED, "ENROLLMENT", enrollmentId, occurredAt);
  }
}

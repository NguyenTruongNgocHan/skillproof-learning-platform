package com.skillproof.backend.course.activity;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.Instant;
import org.junit.jupiter.api.Test;

class LearningActivityTimePolicyTest {
  @Test
  void capsCreditedTimeForOneHeartbeat() {
    Instant start = Instant.parse("2026-11-14T10:00:00Z");
    assertEquals(30, LearningActivityService.creditableSeconds(start, start.plusSeconds(30)));
    assertEquals(60, LearningActivityService.creditableSeconds(start, start.plusSeconds(90)));
  }

  @Test
  void creditsNoTimeAcrossIdleTimeout() {
    Instant start = Instant.parse("2026-11-14T10:00:00Z");
    assertEquals(0, LearningActivityService.creditableSeconds(start, start.plusSeconds(121)));
  }

  @Test
  void neverCreditsNegativeElapsedTime() {
    Instant now = Instant.parse("2026-11-14T10:00:00Z");
    assertEquals(0, LearningActivityService.creditableSeconds(now, now.minusSeconds(1)));
  }
}

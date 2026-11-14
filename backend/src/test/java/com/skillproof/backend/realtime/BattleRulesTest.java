package com.skillproof.backend.realtime;

import static org.junit.jupiter.api.Assertions.*;

import com.skillproof.backend.realtime.domain.BattleRules;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class BattleRulesTest {
  private final Instant start = Instant.parse("2026-11-06T00:00:00Z");

  @Test
  void countdownDoesNotOpenQuestion() {
    assertEquals(0, BattleRules.round(start, start.minusMillis(1), 20));
  }

  @Test
  void firstQuestionOpensAtStart() {
    assertEquals(1, BattleRules.round(start, start, 20));
  }

  @Test
  void deadlineBelongsToNextRound() {
    assertEquals(1, BattleRules.round(start, start.plusSeconds(19).plusMillis(999), 20));
    assertEquals(2, BattleRules.round(start, start.plusSeconds(20), 20));
  }

  @Test
  void invalidDurationIsRejected() {
    assertThrows(IllegalArgumentException.class, () -> BattleRules.round(start, start, 0));
  }

  @Test
  void equalRatedWinnerAndLoserHaveSymmetricEffect() {
    assertEquals(16, BattleRules.ratingDelta(1000, 1000, 1, 32));
    assertEquals(-16, BattleRules.ratingDelta(1000, 1000, 0, 32));
  }

  @Test
  void equalRatedDrawDoesNotChangeRating() {
    assertEquals(0, BattleRules.ratingDelta(1000, 1000, 0.5, 32));
  }

  @Test
  void UnderdogWinHasLargerGain() {
    assertTrue(
        BattleRules.ratingDelta(800, 1200, 1, 32) > BattleRules.ratingDelta(1200, 800, 1, 32));
  }

  @Test
  void seasonUsesUtcAndQuarterBoundary() {
    assertEquals("2026-Q4", BattleRules.season(Instant.parse("2026-10-01T00:00:00Z")));
    assertEquals("2026-Q3", BattleRules.season(Instant.parse("2026-09-30T23:59:59Z")));
  }
}

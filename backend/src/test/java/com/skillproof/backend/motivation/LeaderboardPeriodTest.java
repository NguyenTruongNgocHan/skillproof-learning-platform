package com.skillproof.backend.motivation;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;

import com.skillproof.backend.common.exception.BadRequestException;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

class LeaderboardPeriodTest {
  @Test
  void rejectsMalformedMonthBeforeQueryingStorage() {
    MotivationService service = new MotivationService(mock(JdbcTemplate.class), 20, 2, 3, 5, 7);
    assertThrows(BadRequestException.class, () -> service.leaderboard("2026-14", 0));
  }

  @Test
  void rejectsFutureLeaderboardSeason() {
    MotivationService service = new MotivationService(mock(JdbcTemplate.class), 20, 2, 3, 5, 7);
    assertThrows(BadRequestException.class, () -> service.leaderboard("2999-01", 0));
  }

  @Test
  void rejectsInvalidPage() {
    MotivationService service = new MotivationService(mock(JdbcTemplate.class), 20, 2, 3, 5, 7);
    assertThrows(BadRequestException.class, () -> service.leaderboard(null, -1));
  }
}

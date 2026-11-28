package com.skillproof.backend.motivation.application;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public interface MotivationStore {
  UUID openPeriodFor(LocalDate eventDate);
  boolean insertEvent(UUID userId, UUID periodId, String eventType, int points,
      String sourceType, UUID sourceId, java.time.Instant occurredAt);
  List<Map<String, Object>> leaderboard(String periodKey, int limit);
}

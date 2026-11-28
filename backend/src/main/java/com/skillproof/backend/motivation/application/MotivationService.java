package com.skillproof.backend.motivation.application;

import com.skillproof.backend.motivation.domain.MotivationEventType;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class MotivationService {
  private static final ZoneId PERIOD_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
  private final MotivationStore store;
  private final int coursePoints;
  private final int participationPoints;
  private final int victoryPoints;
  private final int contributionPoints;

  public MotivationService(MotivationStore store,
      @Value("${skillproof.motivation.course-points:20}") int coursePoints,
      @Value("${skillproof.motivation.participation-points:2}") int participationPoints,
      @Value("${skillproof.motivation.victory-points:3}") int victoryPoints,
      @Value("${skillproof.motivation.contribution-points:5}") int contributionPoints) {
    if (coursePoints <= 0 || participationPoints <= 0 || victoryPoints <= 0 || contributionPoints <= 0) {
      throw new IllegalArgumentException("Motivation point values must be positive");
    }
    this.store = store;
    this.coursePoints = coursePoints;
    this.participationPoints = participationPoints;
    this.victoryPoints = victoryPoints;
    this.contributionPoints = contributionPoints;
  }

  @Transactional
  public boolean awardForEvent(UUID userId, MotivationEventType type,
      String sourceType, UUID sourceId, Instant occurredAt) {
    int points = switch (type) {
      case COURSE_COMPLETED -> coursePoints;
      case BATTLE_PARTICIPATED -> participationPoints;
      case BATTLE_WON -> victoryPoints;
      case QUESTION_APPROVED, COMMUNITY_CONTRIBUTION_APPROVED -> contributionPoints;
    };
    LocalDate eventDate = occurredAt.atZone(PERIOD_ZONE).toLocalDate();
    UUID periodId = store.openPeriodFor(eventDate);
    if (periodId == null) return false;
    return store.insertEvent(userId, periodId, type.name(), points, sourceType, sourceId, occurredAt);
  }

  @Transactional(readOnly = true)
  public List<Map<String, Object>> leaderboard(String periodKey, int requestedLimit) {
    return store.leaderboard(periodKey, Math.max(1, Math.min(requestedLimit, 100)));
  }
}

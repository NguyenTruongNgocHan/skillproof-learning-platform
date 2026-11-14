package com.skillproof.backend.motivation;

import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.DateTimeException;
import java.sql.Timestamp;
import com.skillproof.backend.common.exception.BadRequestException;
import java.util.List;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class MotivationService {
  private enum Kind {
    COURSE_COMPLETED, BATTLE_PARTICIPATED, BATTLE_WON, BATTLE_INVALIDATED, QUESTION_APPROVED
  }

  public record Entry(UUID sourceId, String kind, int points, Instant occurredAt) {}

  private static final int PAGE_SIZE = 20;
  private final JdbcTemplate db;
  private final int coursePoints;
  private final int participationPoints;
  private final int victoryPoints;
  private final int contributionPoints;
  private final int inactivityDays;

  public MotivationService(
      JdbcTemplate db,
      @Value("${skillproof.motivation.course-points:20}") int coursePoints,
      @Value("${skillproof.motivation.participation-points:2}") int participationPoints,
      @Value("${skillproof.motivation.victory-points:3}") int victoryPoints,
      @Value("${skillproof.motivation.contribution-points:5}") int contributionPoints,
      @Value("${skillproof.motivation.inactivity-days:7}") int inactivityDays) {
    if (coursePoints <= 0 || participationPoints <= 0 || victoryPoints <= 0 || contributionPoints <= 0 || inactivityDays <= 0
        || (long) participationPoints + victoryPoints > Integer.MAX_VALUE) {
      throw new IllegalArgumentException("Invalid motivation point configuration");
    }
    this.db = db;
    this.coursePoints = coursePoints;
    this.participationPoints = participationPoints;
    this.victoryPoints = victoryPoints;
    this.contributionPoints = contributionPoints;
    this.inactivityDays = inactivityDays;
  }

  @Transactional(propagation = Propagation.MANDATORY)
  public void courseCompleted(UUID learner, UUID enrollment) {
    credit(learner, enrollment, Kind.COURSE_COMPLETED, coursePoints);
  }

  @Transactional(propagation = Propagation.MANDATORY)
  public void battleCompleted(UUID battle, UUID learner, boolean winner, boolean participated) {
    if (participated) {
      credit(learner, battle, Kind.BATTLE_PARTICIPATED, participationPoints);
    }
    if (winner) {
      credit(learner, battle, Kind.BATTLE_WON, victoryPoints);
    }
  }

  @Transactional(propagation = Propagation.MANDATORY)
  public void questionApproved(UUID learner, UUID contribution) {
    credit(learner, contribution, Kind.QUESTION_APPROVED, contributionPoints);
  }

  @Transactional(propagation = Propagation.MANDATORY)
  public void invalidateBattle(UUID battle) {
    db.update("""
        INSERT INTO motivation_event(learner_id, source_id, kind, points, scoring_at)
        SELECT learner_id, source_id, ?, -sum(points), min(scoring_at)
        FROM motivation_event
        WHERE source_id = ? AND kind IN (?, ?)
        GROUP BY learner_id, source_id
        ON CONFLICT (learner_id, kind, source_id) DO NOTHING
        """, Kind.BATTLE_INVALIDATED.name(), battle,
        Kind.BATTLE_PARTICIPATED.name(), Kind.BATTLE_WON.name());
  }

  private void credit(UUID learner, UUID source, Kind kind, int points) {
    db.update("""
        INSERT INTO motivation_event(learner_id, source_id, kind, points, scoring_at)
        VALUES (?, ?, ?, ?, now())
        ON CONFLICT (learner_id, kind, source_id) DO NOTHING
        """, learner, source, kind.name(), points);
  }

  public List<Entry> history(UUID learner, int page) {
    return db.query("""
        SELECT source_id, kind, points, occurred_at
        FROM motivation_event WHERE learner_id = ?
        ORDER BY occurred_at DESC, source_id, kind LIMIT ? OFFSET ?
        """, (row, index) -> new Entry(
        row.getObject("source_id", UUID.class), row.getString("kind"),
        row.getInt("points"), row.getTimestamp("occurred_at").toInstant()),
        learner, PAGE_SIZE, Math.max(0L, page) * PAGE_SIZE);
  }

  public record Standing(UUID learnerId, String displayName, long points, long standing,
      long achievementPoints, long activityPoints, boolean active) {}

  public record Leaderboard(String period, Instant resetsAt, List<Standing> entries) {}

  private static final ZoneId LEADERBOARD_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

  public Leaderboard leaderboard(String requestedMonth, int page) {
    if (page < 0 || page > 100000) {
      throw new BadRequestException("PAGE_INVALID", "Page must be between 0 and 100000");
    }
    YearMonth month;
    try {
      month = requestedMonth == null || requestedMonth.isBlank()
          ? YearMonth.from(Instant.now().atZone(LEADERBOARD_ZONE))
          : YearMonth.parse(requestedMonth);
    } catch (DateTimeException ex) {
      throw new BadRequestException("LEADERBOARD_PERIOD_INVALID", "Month must use YYYY-MM format");
    }
    Instant start = month.atDay(1).atStartOfDay(LEADERBOARD_ZONE).toInstant();
    Instant end = month.plusMonths(1).atDay(1).atStartOfDay(LEADERBOARD_ZONE).toInstant();
    if (month.atDay(1).isAfter(YearMonth.from(Instant.now().atZone(LEADERBOARD_ZONE)).atDay(1))) {
      throw new BadRequestException("LEADERBOARD_PERIOD_FUTURE", "Future leaderboard periods are unavailable");
    }
    Instant asOf = end.isAfter(Instant.now()) ? Instant.now() : end;
    List<Standing> entries = db.query("""
        WITH balances AS (
          SELECT m.learner_id, u.display_name,
              coalesce(sum(m.points) FILTER (WHERE m.scoring_at >= ? AND m.scoring_at < ?
                  AND m.kind IN ('COURSE_COMPLETED','QUESTION_APPROVED')), 0) AS achievement_points,
              coalesce(sum(m.points) FILTER (WHERE m.scoring_at >= ? AND m.scoring_at < ?
                  AND m.kind IN ('BATTLE_PARTICIPATED','BATTLE_WON','BATTLE_INVALIDATED')), 0) AS battle_points,
              greatest(
                  max(m.occurred_at) FILTER (WHERE m.kind <> 'BATTLE_INVALIDATED' AND m.occurred_at <= ?),
                  (SELECT max(s.occurred_at) FROM learning_signal s
                    WHERE s.learner_id = m.learner_id AND s.kind IN
                      ('RESOURCE_COMPLETED','LESSON_COMPLETED','ASSESSMENT_FINALIZED','ASSIGNMENT_SUBMITTED')
                      AND s.occurred_at <= ?),
                  (SELECT max(a.occurred_at) FROM learning_activity_event a
                    WHERE a.learner_id = m.learner_id AND a.occurred_at <= ?),
                  (SELECT max(p.occurred_at) FROM personal_activity_event p
                    WHERE p.actor_id = m.learner_id AND p.event_type = 'ACTION'
                      AND p.occurred_at <= ?)
              ) >= ? - make_interval(days => ?) AS active
          FROM motivation_event m
          JOIN learner_visibility v ON v.learner_id = m.learner_id AND v.leaderboard_visible
          JOIN user_account u ON u.id = m.learner_id AND u.status = 'ACTIVE'
          GROUP BY m.learner_id, u.display_name
        ), scored AS (
          SELECT *, CASE WHEN active THEN battle_points ELSE 0 END AS activity_points
          FROM balances
        )
        SELECT learner_id, display_name, achievement_points, activity_points, active,
            achievement_points + activity_points AS points,
            rank() OVER (ORDER BY achievement_points + activity_points DESC) AS standing
        FROM scored WHERE achievement_points + activity_points > 0
        ORDER BY points DESC, learner_id LIMIT ? OFFSET ?
        """, (row, index) -> new Standing(row.getObject("learner_id", UUID.class),
        row.getString("display_name"), row.getLong("points"), row.getLong("standing"),
        row.getLong("achievement_points"), row.getLong("activity_points"), row.getBoolean("active")),
        Timestamp.from(start), Timestamp.from(end), Timestamp.from(start), Timestamp.from(end),
        Timestamp.from(asOf), Timestamp.from(asOf), Timestamp.from(asOf),
        Timestamp.from(asOf), inactivityDays,
        PAGE_SIZE, Math.max(0L, page) * PAGE_SIZE);
    Instant nextReset = month.plusMonths(1).atDay(1).atStartOfDay(LEADERBOARD_ZONE).toInstant();
    return new Leaderboard(month.toString(), nextReset, entries);
  }
}

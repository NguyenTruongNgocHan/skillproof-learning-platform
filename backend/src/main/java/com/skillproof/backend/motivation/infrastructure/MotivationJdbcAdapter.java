package com.skillproof.backend.motivation.infrastructure;

import com.skillproof.backend.motivation.application.MotivationStore;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class MotivationJdbcAdapter implements MotivationStore {
  private static final ZoneId PERIOD_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
  private final JdbcTemplate jdbc;
  public MotivationJdbcAdapter(JdbcTemplate jdbc) { this.jdbc = jdbc; }
  @Override
  public UUID openPeriodFor(LocalDate eventDate) {
    // Period rows are created lazily so a fresh database can award points without
    // relying on a manually seeded leaderboard period. Historical events are kept
    // in a closed period; only the current month accepts new scoring events.
    LocalDate today = LocalDate.now(PERIOD_ZONE);
    YearMonth month = YearMonth.from(eventDate);
    LocalDate startsOn = month.atDay(1);
    LocalDate endsOn = month.atEndOfMonth();
    String periodKey = month.toString();
    String status = !today.isBefore(startsOn) && !today.isAfter(endsOn) ? "OPEN" : "CLOSED";
    jdbc.update("update motivation_period set status='CLOSED' where ends_on < ? and status='OPEN'",
        today.withDayOfMonth(1));
    jdbc.update(
        "insert into motivation_period(period_key,starts_on,ends_on,status) values(?,?,?,?) "
            + "on conflict(period_key) do update set status=excluded.status",
        periodKey, startsOn, endsOn, status);
    return jdbc.query(
        "select id from motivation_period where period_key=?",
        rs -> rs.next() ? rs.getObject(1, UUID.class) : null, periodKey);
  }
  @Override
  public boolean insertEvent(UUID userId, UUID periodId, String eventType, int points,
      String sourceType, UUID sourceId, Instant occurredAt) {
    return jdbc.update(
        "insert into motivation_event(user_id,period_id,event_type,points_delta,source_type,source_id,occurred_at) "
            + "values(?,?,?,?,?,?,?) on conflict(user_id,event_type,source_type,source_id) do nothing",
        userId, periodId, eventType, points, sourceType, sourceId, Timestamp.from(occurredAt)) == 1;
  }
  @Override
  public List<Map<String, Object>> leaderboard(String periodKey, int limit) {
    return jdbc.queryForList(
        "select u.id,u.display_name,coalesce(sum(e.points_delta),0)::integer points "
            + "from motivation_period p join motivation_event e on e.period_id=p.id "
            + "join user_account u on u.id=e.user_id where p.period_key=? "
            + "group by u.id,u.display_name order by points desc,u.id limit ?",
        periodKey, limit);
  }
}

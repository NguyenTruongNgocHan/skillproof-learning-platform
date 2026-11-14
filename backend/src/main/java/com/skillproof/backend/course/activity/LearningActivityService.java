package com.skillproof.backend.course.activity;

import static com.skillproof.backend.common.feature.FeatureSupport.allow;
import static com.skillproof.backend.common.feature.FeatureSupport.check;

import com.skillproof.backend.common.exception.ConflictException;
import com.skillproof.backend.common.exception.NotFoundException;
import com.skillproof.backend.identity.contract.IdentityAccessQuery;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Server-timed learner activity. Client timestamps and client duration are never accepted. */
@Service
public class LearningActivityService {
  private static final long MAX_CREDIT_PER_HEARTBEAT_SECONDS = 60;
  private static final long SESSION_IDLE_TIMEOUT_SECONDS = 120;

  public record Session(
      UUID id,
      UUID enrollmentId,
      UUID courseVersionId,
      UUID lessonId,
      UUID resourceId,
      String targetType,
      UUID targetId,
      String status,
      Instant startedAt,
      Instant endedAt,
      long activeSeconds) {}

  private final JdbcTemplate jdbc;
  private final IdentityAccessQuery identities;
  private final int retentionDays;

  public LearningActivityService(JdbcTemplate jdbc, IdentityAccessQuery identities,
      @Value("${skillproof.learning.activity-retention-days:730}") int retentionDays) {
    if (retentionDays < 30 || retentionDays > 3650) {
      throw new IllegalArgumentException("Learning activity retention must be 30..3650 days");
    }
    this.jdbc = jdbc;
    this.identities = identities;
    this.retentionDays = retentionDays;
  }

  @Transactional
  public Session start(UUID learner, UUID enrollmentId, String rawTargetType,
      UUID targetId, UUID clientEventId) {
    allow(identities.isActiveLearner(learner));
    check(clientEventId != null && targetId != null, "LEARNING_ACTIVITY_INPUT");
    String type = rawTargetType == null ? "" : rawTargetType.trim().toUpperCase();
    check(type.equals("LESSON") || type.equals("RESOURCE"), "LEARNING_ACTIVITY_TARGET");

    UUID prior = jdbc.query("SELECT id FROM learning_activity_session WHERE start_event_id = ?",
        rs -> rs.next() ? rs.getObject(1, UUID.class) : null, clientEventId);
    if (prior != null) {
      Session existing = readOwned(learner, prior);
      check(existing.enrollmentId().equals(enrollmentId)
          && existing.targetType().equals(type) && existing.targetId().equals(targetId),
          "CLIENT_EVENT_ID_REUSED");
      return existing;
    }

    Map<String, Object> enrollment = jdbc.query("""
        SELECT version_id, status FROM enrollment
        WHERE id = ? AND learner_id = ? FOR UPDATE
        """, rs -> rs.next()
            ? Map.of("versionId", rs.getObject("version_id", UUID.class),
                "status", rs.getString("status")) : null, enrollmentId, learner);
    if (enrollment == null) throw new NotFoundException("ENROLLMENT_NOT_FOUND", "Enrollment not found");
    check("ACTIVE".equals(enrollment.get("status")), "ENROLLMENT_NOT_ACTIVE");
    UUID versionId = (UUID) enrollment.get("versionId");
    Map<String, Object> target = target(type, targetId, versionId);
    check(target != null, "LEARNING_ACTIVITY_TARGET_NOT_IN_VERSION");

    Integer active = jdbc.queryForObject(
        "SELECT count(*) FROM learning_activity_session WHERE enrollment_id=? AND status='ACTIVE'",
        Integer.class, enrollmentId);
    check(active == null || active == 0, "ACTIVE_LEARNING_SESSION_EXISTS");
    UUID id = UUID.randomUUID();
    UUID lessonId = (UUID) target.get("lessonId");
    UUID resourceId = type.equals("RESOURCE") ? targetId : null;
    Instant now = Instant.now();
    jdbc.update("""
        INSERT INTO learning_activity_session(id, learner_id, enrollment_id, course_version_id,
            lesson_id, resource_id, target_type, target_id, start_event_id, status,
            started_at, last_heartbeat_at)
        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, 'ACTIVE', ?, ?)
        """, id, learner, enrollmentId, versionId, lessonId, resourceId, type, targetId,
        clientEventId, Timestamp.from(now), Timestamp.from(now));
    append(id, learner, clientEventId, "STARTED", now, 0, Map.of());
    return readOwned(learner, id);
  }

  @Transactional
  public Session heartbeat(UUID learner, UUID sessionId, UUID clientEventId) {
    return transition(learner, sessionId, clientEventId, "HEARTBEAT");
  }

  @Transactional
  public Session pause(UUID learner, UUID sessionId, UUID clientEventId) {
    return transition(learner, sessionId, clientEventId, "PAUSED");
  }

  @Transactional
  public Session resume(UUID learner, UUID sessionId, UUID clientEventId) {
    return transition(learner, sessionId, clientEventId, "RESUMED");
  }

  @Transactional
  public Session complete(UUID learner, UUID sessionId, UUID clientEventId) {
    return transition(learner, sessionId, clientEventId, "COMPLETED");
  }

  @Transactional
  public Session exit(UUID learner, UUID sessionId, UUID clientEventId) {
    return transition(learner, sessionId, clientEventId, "EXITED");
  }

  private Session transition(UUID learner, UUID sessionId, UUID eventId, String eventType) {
    allow(identities.isActiveLearner(learner));
    check(eventId != null, "CLIENT_EVENT_ID_REQUIRED");
    Map<String, Object> session = jdbc.query("""
        SELECT id, enrollment_id, course_version_id, lesson_id, resource_id, target_type,
            status, started_at, last_heartbeat_at, ended_at, active_seconds
        FROM learning_activity_session WHERE id=? AND learner_id=? FOR UPDATE
        """, rs -> rs.next() ? Map.of(
            "status", rs.getString("status"),
            "lastHeartbeatAt", rs.getTimestamp("last_heartbeat_at").toInstant()) : null,
        sessionId, learner);
    if (session == null) throw new NotFoundException("LEARNING_SESSION_NOT_FOUND", "Learning session not found");

    Map<String, Object> prior = jdbc.query("""
        SELECT session_id, event_type FROM learning_activity_event WHERE client_event_id=?
        """, rs -> rs.next() ? Map.of("sessionId", rs.getObject("session_id", UUID.class),
            "eventType", rs.getString("event_type")) : null, eventId);
    if (prior != null) {
      check(sessionId.equals(prior.get("sessionId")) && eventType.equals(prior.get("eventType")),
          "CLIENT_EVENT_ID_REUSED");
      return readOwned(learner, sessionId);
    }

    String status = (String) session.get("status");
    Instant now = Instant.now();
    if (eventType.equals("HEARTBEAT")) {
      check(status.equals("ACTIVE"), "LEARNING_SESSION_NOT_ACTIVE");
      long delta = creditableSeconds((Instant) session.get("lastHeartbeatAt"), now);
      if (Duration.between((Instant) session.get("lastHeartbeatAt"), now).getSeconds()
          > SESSION_IDLE_TIMEOUT_SECONDS) {
        jdbc.update("UPDATE learning_activity_session SET status='TIMED_OUT', ended_at=? WHERE id=?",
            Timestamp.from(now), sessionId);
        append(sessionId, learner, eventId, "TIMED_OUT", now, 0, Map.of("reason", "IDLE_TIMEOUT"));
      } else {
        jdbc.update("""
            UPDATE learning_activity_session SET active_seconds=active_seconds+?, last_heartbeat_at=?
            WHERE id=?
            """, delta, Timestamp.from(now), sessionId);
        append(sessionId, learner, eventId, "HEARTBEAT", now, delta, Map.of());
      }
      return readOwned(learner, sessionId);
    }
    if (eventType.equals("RESUMED")) {
      check(status.equals("PAUSED"), "LEARNING_SESSION_NOT_PAUSED");
      jdbc.update("UPDATE learning_activity_session SET status='ACTIVE', last_heartbeat_at=? WHERE id=?",
          Timestamp.from(now), sessionId);
      append(sessionId, learner, eventId, eventType, now, 0, Map.of());
      return readOwned(learner, sessionId);
    }
    check(status.equals("ACTIVE") || status.equals("PAUSED"), "LEARNING_SESSION_TERMINAL");
    long delta = status.equals("ACTIVE")
        ? creditableSeconds((Instant) session.get("lastHeartbeatAt"), now) : 0;
    String next = switch (eventType) {
      case "PAUSED" -> "PAUSED";
      case "COMPLETED" -> "COMPLETED";
      case "EXITED" -> "EXITED";
      default -> throw new ConflictException("LEARNING_SESSION_TRANSITION", "Unsupported session transition");
    };
    boolean terminal = !next.equals("PAUSED");
    jdbc.update("""
        UPDATE learning_activity_session SET status=?, active_seconds=active_seconds+?,
            last_heartbeat_at=?, ended_at=? WHERE id=?
        """, next, delta, Timestamp.from(now), terminal ? Timestamp.from(now) : null, sessionId);
    append(sessionId, learner, eventId, eventType, now, delta, Map.of());
    return readOwned(learner, sessionId);
  }

  @Scheduled(fixedDelayString = "${skillproof.learning.activity-timeout-scan-ms:30000}")
  @Transactional
  public void timeoutIdleSessions() {
    List<UUID> stale = jdbc.query("""
        SELECT id FROM learning_activity_session
        WHERE status='ACTIVE' AND last_heartbeat_at < now() - interval '120 seconds'
        ORDER BY last_heartbeat_at LIMIT 100 FOR UPDATE SKIP LOCKED
        """, (rs, row) -> rs.getObject(1, UUID.class));
    for (UUID id : stale) {
      UUID learner = jdbc.queryForObject(
          "SELECT learner_id FROM learning_activity_session WHERE id=?", UUID.class, id);
      Instant now = Instant.now();
      jdbc.update("UPDATE learning_activity_session SET status='TIMED_OUT', ended_at=? WHERE id=?",
          Timestamp.from(now), id);
      append(id, learner, UUID.randomUUID(), "TIMED_OUT", now, 0, Map.of("reason", "IDLE_TIMEOUT"));
    }
  }

  @Scheduled(fixedDelayString = "${skillproof.learning.activity-retention-scan-ms:86400000}")
  @Transactional
  public void purgeExpiredActivity() {
    Instant cutoff = Instant.now().minus(Duration.ofDays(retentionDays));
    jdbc.update("DELETE FROM personal_activity_event WHERE occurred_at < ?", Timestamp.from(cutoff));
    jdbc.update("""
        DELETE FROM learning_activity_event e
        USING learning_activity_session s
        WHERE e.session_id=s.id AND s.status <> 'ACTIVE' AND s.started_at < ?
        """, Timestamp.from(cutoff));
    jdbc.update("""
        DELETE FROM learning_activity_session
        WHERE status <> 'ACTIVE' AND started_at < ?
        """, Timestamp.from(cutoff));
  }

  private Map<String, Object> target(String type, UUID targetId, UUID versionId) {
    if (type.equals("LESSON")) {
      return jdbc.query("""
          SELECT l.id AS lesson_id FROM course_lesson l
          JOIN course_module m ON m.id=l.module_id
          WHERE l.id=? AND m.version_id=?
          """, rs -> rs.next() ? Map.of("lessonId", rs.getObject(1, UUID.class)) : null,
          targetId, versionId);
    }
    return jdbc.query("""
        SELECT r.lesson_id FROM course_resource r JOIN course_module m ON m.id=r.module_id
        WHERE r.id=? AND m.version_id=?
        """, rs -> rs.next() ? Map.of("lessonId", rs.getObject(1, UUID.class)) : null,
        targetId, versionId);
  }

  private void append(UUID session, UUID learner, UUID eventId, String type,
      Instant at, long delta, Map<String, Object> data) {
    jdbc.update("""
        INSERT INTO learning_activity_event(id,session_id,learner_id,client_event_id,event_type,
            occurred_at,active_seconds_delta,event_data)
        VALUES (?,?,?,?,?,?,?,CAST(? AS jsonb))
        """, UUID.randomUUID(), session, learner, eventId, type, Timestamp.from(at), delta,
        data.isEmpty() ? "{}" : "{\"reason\":\"" + data.get("reason") + "\"}");
  }

  private Session readOwned(UUID learner, UUID id) {
    return jdbc.query("""
        SELECT id,enrollment_id,course_version_id,lesson_id,resource_id,target_type,target_id,status,
            started_at,ended_at,active_seconds
        FROM learning_activity_session WHERE id=? AND learner_id=?
        """, rs -> {
          if (!rs.next()) throw new NotFoundException("LEARNING_SESSION_NOT_FOUND", "Learning session not found");
          return new Session(rs.getObject("id", UUID.class),
              rs.getObject("enrollment_id", UUID.class), rs.getObject("course_version_id", UUID.class),
              rs.getObject("lesson_id", UUID.class), rs.getObject("resource_id", UUID.class),
              rs.getString("target_type"), rs.getObject("target_id", UUID.class),
              rs.getString("status"),
              rs.getTimestamp("started_at").toInstant(),
              rs.getTimestamp("ended_at") == null ? null : rs.getTimestamp("ended_at").toInstant(),
              rs.getLong("active_seconds"));
        }, id, learner);
  }

  static long creditableSeconds(Instant lastHeartbeat, Instant now) {
    long elapsed = Math.max(0, Duration.between(lastHeartbeat, now).getSeconds());
    return elapsed > SESSION_IDLE_TIMEOUT_SECONDS
        ? 0 : Math.min(elapsed, MAX_CREDIT_PER_HEARTBEAT_SECONDS);
  }
}

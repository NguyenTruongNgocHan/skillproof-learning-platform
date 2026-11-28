package com.skillproof.backend.notification.infrastructure;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.skillproof.backend.battle.infrastructure.BattleWebSocketSessionRegistry;
import com.skillproof.backend.operations.infrastructure.OutboxRelay.OutboxMessage;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/** Pushes persisted notification events to connected account sockets. */
@Component
public class NotificationRealtimePublisher {
  private final JdbcTemplate jdbc;
  private final ObjectMapper json;
  private final BattleWebSocketSessionRegistry sessions;

  public NotificationRealtimePublisher(JdbcTemplate jdbc, ObjectMapper json,
      BattleWebSocketSessionRegistry sessions) {
    this.jdbc = jdbc;
    this.json = json;
    this.sessions = sessions;
  }

  @EventListener
  public void onOutboxEvent(OutboxMessage event) {
    if (!"NOTIFICATION_CREATED".equals(event.eventType())
        || !"notification".equals(event.aggregateType())) return;

    UUID notificationId = event.aggregateId();
    Map<String, Object> notice = jdbc.queryForMap(
        "select id,recipient_user_id,notification_type,subject_type,subject_id,payload::text payload,created_at,read_at "
            + "from notification where id=?", notificationId);
    UUID recipientId = (UUID) notice.get("recipient_user_id");
    Map<String, Object> payload = new LinkedHashMap<>();
    payload.put("id", notice.get("id"));
    payload.put("category", notice.get("notification_type"));
    payload.put("subjectType", notice.get("subject_type"));
    payload.put("subjectId", notice.get("subject_id"));
    Object decodedPayload;
    try {
      decodedPayload = json.readValue(String.valueOf(notice.get("payload")), Map.class);
    } catch (Exception ignored) {
      decodedPayload = Map.of("message", "You have a new notification.");
    }
    payload.put("message", decodedPayload);
    payload.put("createdAt", notice.get("created_at"));
    payload.put("readAt", notice.get("read_at"));

    Map<String, Object> frame = new LinkedHashMap<>();
    frame.put("type", "notification.created");
    frame.put("requestId", null);
    frame.put("eventId", UUID.randomUUID().toString());
    frame.put("serverTime", Instant.now().toString());
    frame.put("payload", payload);
    try {
      String encoded = json.writeValueAsString(frame);
      if (sessions.send(recipientId, encoded)) {
        jdbc.update("update notification_delivery set status='SENT',attempts=attempts+1,last_error=null,"
                + "attempted_at=now(),delivered_at=now() where notification_id=? and channel='PUSH'",
            notificationId);
      }
    } catch (Exception exception) {
      jdbc.update("update notification_delivery set status='FAILED',attempts=attempts+1,"
              + "last_error=?,attempted_at=now() where notification_id=? and channel='PUSH'",
          safeMessage(exception), notificationId);
    }
  }

  private String safeMessage(Exception exception) {
    String message = exception.getMessage();
    if (message == null || message.isBlank()) return "Realtime notification delivery failed";
    return message.substring(0, Math.min(message.length(), 500));
  }
}

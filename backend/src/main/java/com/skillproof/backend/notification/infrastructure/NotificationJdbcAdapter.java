package com.skillproof.backend.notification.infrastructure;

import com.skillproof.backend.notification.application.NotificationStore;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class NotificationJdbcAdapter implements NotificationStore {
  private final JdbcTemplate jdbc;
  public NotificationJdbcAdapter(JdbcTemplate jdbc) { this.jdbc = jdbc; }

  @Override
  public UUID create(UUID recipientId, String type, String subjectType, UUID subjectId, String payload) {
    return jdbc.queryForObject(
        "insert into notification(recipient_user_id,notification_type,subject_type,subject_id,payload) "
            + "values(?,?,?,?,cast(? as jsonb)) returning id",
        UUID.class, recipientId, type, subjectType, subjectId, payload);
  }
  @Override
  public void createDelivery(UUID notificationId, String channel) {
    jdbc.update(
        "insert into notification_delivery(notification_id,channel,status) values(?,?,'PENDING') "
            + "on conflict(notification_id,channel) do nothing", notificationId, channel);
  }
  @Override
  public void enqueueCreatedEvent(UUID notificationId) {
    jdbc.update(
        "insert into outbox_event(event_type,aggregate_type,aggregate_id,payload) "
            + "values('NOTIFICATION_CREATED','notification',?,cast(? as jsonb))",
        notificationId, "{\"notificationId\":\"" + notificationId + "\"}");
  }
  @Override
  public List<Map<String, Object>> findForRecipient(UUID recipientId, int limit, int offset) {
    return jdbc.queryForList(
        "select id,notification_type,subject_type,subject_id,payload::text payload,created_at,read_at "
            + "from notification where recipient_user_id=? order by created_at desc,id desc limit ? offset ?",
        recipientId, limit, offset);
  }
  @Override
  public long countForRecipient(UUID recipientId) {
    return jdbc.queryForObject("select count(*) from notification where recipient_user_id=?", Long.class, recipientId);
  }
  @Override
  public long countUnreadForRecipient(UUID recipientId) {
    return jdbc.queryForObject("select count(*) from notification where recipient_user_id=? and read_at is null", Long.class, recipientId);
  }
  @Override
  public boolean markRead(UUID notificationId, UUID recipientId) {
    return jdbc.update(
        "update notification set read_at=coalesce(read_at,now()) where id=? and recipient_user_id=?",
        notificationId, recipientId) == 1;
  }
}

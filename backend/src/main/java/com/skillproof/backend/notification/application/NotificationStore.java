package com.skillproof.backend.notification.application;

import java.util.List;
import java.util.Map;
import java.util.UUID;

public interface NotificationStore {
  UUID create(UUID recipientId, String type, String subjectType, UUID subjectId, String payloadJson);
  void createDelivery(UUID notificationId, String channel);
  void enqueueCreatedEvent(UUID notificationId);
  List<Map<String, Object>> findForRecipient(UUID recipientId, int limit, int offset);
  long countForRecipient(UUID recipientId);
  long countUnreadForRecipient(UUID recipientId);
  boolean markRead(UUID notificationId, UUID recipientId);
}

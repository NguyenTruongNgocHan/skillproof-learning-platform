package com.skillproof.backend.notification.application;

import com.skillproof.backend.common.domain.BusinessException;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class NotificationQueryService {
  private final NotificationStore store;
  public NotificationQueryService(NotificationStore store) { this.store = store; }
  @Transactional(readOnly = true)
  public Map<String, Object> page(UUID recipientId, int requestedLimit, int requestedOffset) {
    int limit = Math.max(1, Math.min(requestedLimit, 100));
    int offset = Math.max(0, requestedOffset);
    return Map.of(
        "content", store.findForRecipient(recipientId, limit, offset),
        "totalElements", store.countForRecipient(recipientId),
        "unreadCount", store.countUnreadForRecipient(recipientId),
        "limit", limit,
        "offset", offset);
  }
  @Transactional
  public void markRead(UUID notificationId, UUID recipientId) {
    if (!store.markRead(notificationId, recipientId)) {
      throw BusinessException.notFound("NOTIFICATION_NOT_FOUND", "Notification was not found");
    }
  }
}

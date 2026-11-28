package com.skillproof.backend.notification.application;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class NotificationService {
  private static final Set<String> CHANNELS = Set.of("IN_APP", "EMAIL", "PUSH");
  private final NotificationStore store;
  private final ObjectMapper mapper;
  public NotificationService(NotificationStore store, ObjectMapper mapper) {
    this.store = store; this.mapper = mapper;
  }

  @Transactional
  public UUID notify(NotificationCommand command) {
    for (String channel : command.channels()) {
      if (!CHANNELS.contains(channel)) throw new IllegalArgumentException("Unsupported notification channel");
    }
    UUID id = store.create(command.recipientUserId(), command.notificationType(),
        command.subjectType(), command.subjectId(), serialize(command.payload()));
    command.channels().forEach(channel -> store.createDelivery(id, channel));
    store.enqueueCreatedEvent(id);
    return id;
  }

  private String serialize(Object payload) {
    try { return mapper.writeValueAsString(payload); }
    catch (JsonProcessingException ex) { throw new IllegalArgumentException("Notification payload is not JSON serializable", ex); }
  }
}

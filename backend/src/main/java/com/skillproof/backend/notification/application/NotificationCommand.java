package com.skillproof.backend.notification.application;
import java.util.*;
public record NotificationCommand(UUID recipientUserId,String notificationType,String subjectType,UUID subjectId,Map<String,Object> payload,Set<String> channels) { public NotificationCommand { payload=payload==null?Map.of():Map.copyOf(payload);channels=channels==null||channels.isEmpty()?Set.of("IN_APP"):Set.copyOf(channels); } }

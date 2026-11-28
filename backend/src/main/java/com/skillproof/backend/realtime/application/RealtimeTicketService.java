package com.skillproof.backend.realtime.application;

import com.skillproof.backend.common.domain.BusinessException;
import com.skillproof.backend.identity.domain.AccountStatus;
import com.skillproof.backend.identity.domain.AuthenticatedActor;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.Base64;
import java.util.List;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;

/** Issues single-use, short-lived credentials for authenticated realtime sockets. */
@Service
public class RealtimeTicketService {
  private static final String PREFIX = "skillproof:ws-ticket:";
  private static final DefaultRedisScript<String> CONSUME = new DefaultRedisScript<>(
      "return redis.call('GETDEL', KEYS[1])", String.class);

  private final StringRedisTemplate redis;
  private final SecureRandom random = new SecureRandom();
  private final long ttlSeconds;

  public RealtimeTicketService(StringRedisTemplate redis,
      @Value("${skillproof.realtime.websocket-ticket-ttl-seconds:60}") long ttlSeconds) {
    if (ttlSeconds < 10 || ttlSeconds > 300) {
      throw new IllegalArgumentException("WebSocket ticket TTL must be between 10 and 300 seconds");
    }
    this.redis = redis;
    this.ttlSeconds = ttlSeconds;
  }

  public String issue(AuthenticatedActor actor) {
    if (actor == null || actor.status() != AccountStatus.ACTIVE) {
      throw BusinessException.unauthorized("ACTIVE_ACCOUNT_REQUIRED", "An active account is required");
    }
    byte[] bytes = new byte[32];
    random.nextBytes(bytes);
    String ticket = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    redis.opsForValue().set(PREFIX + ticket, actor.userId().toString(), Duration.ofSeconds(ttlSeconds));
    return ticket;
  }

  public UUID consume(String ticket) {
    if (ticket == null || ticket.length() < 40 || ticket.length() > 64) {
      throw BusinessException.unauthorized("WS_TICKET_INVALID", "WebSocket ticket is invalid or expired");
    }
    String value = redis.execute(CONSUME, List.of(PREFIX + ticket));
    try {
      return value == null ? null : UUID.fromString(value);
    } catch (IllegalArgumentException exception) {
      throw BusinessException.unauthorized("WS_TICKET_INVALID", "WebSocket ticket is invalid or expired");
    }
  }

  public long ttlSeconds() {
    return ttlSeconds;
  }
}

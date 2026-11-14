package com.skillproof.backend.realtime.infrastructure;

import com.skillproof.backend.realtime.application.BattleService;
import java.util.*;
import java.util.concurrent.*;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.*;
import org.springframework.web.socket.handler.TextWebSocketHandler;
import org.springframework.web.util.UriComponentsBuilder;
import tools.jackson.databind.ObjectMapper;

@Component
public class BattleWebSocket extends TextWebSocketHandler {
  private final BattleService service;
  private final ObjectMapper json;
  private final Map<String, WebSocketSession> sockets = new ConcurrentHashMap<>();
  private final Map<String, BattleService.Connection> connections = new ConcurrentHashMap<>();

  public BattleWebSocket(BattleService s, ObjectMapper j) {
    service = s;
    json = j;
  }

  @Override
  public void afterConnectionEstablished(WebSocketSession session) throws Exception {
    try {
      String ticket =
          UriComponentsBuilder.fromUri(session.getUri())
              .build()
              .getQueryParams()
              .getFirst("ticket");
      var c = service.consume(ticket);
      service.live(c, session.getId());
      connections.put(session.getId(), c);
      sockets.put(session.getId(), session);
      send(session, "connected", null, Map.of("heartbeatSeconds", 15));
    } catch (RuntimeException e) {
      session.close(CloseStatus.POLICY_VIOLATION);
    }
  }

  @Override
  protected void handleTextMessage(WebSocketSession socket, TextMessage message) throws Exception {
    String request = null;
    try {
      if (message.getPayloadLength() > 16384)
        throw new IllegalArgumentException("MESSAGE_TOO_LARGE");
      var c = connections.get(socket.getId());
      service.authorize(c, socket.getId());
      var n = json.readTree(message.getPayload());
      request = n.path("requestId").asText();
      UUID.fromString(request);
      String type = n.path("type").asText();
      var p = n.path("payload");
      UUID battle = n.hasNonNull("battleId") ? UUID.fromString(n.get("battleId").asText()) : null;
      Object result =
          switch (type) {
            case "heartbeat" -> Map.of("alive", true);
            case "queue.join" ->
                service.join(c.actor(), UUID.fromString(p.path("skillId").asText()));
            case "queue.leave" -> {
              service.leave(c.actor());
              yield Map.of("left", true);
            }
            case "battle.ready" -> {
              service.ready(c.actor(), battle);
              yield service.snapshot(c.actor(), battle);
            }
            case "battle.answer.submit" ->
                service.answer(
                    c.actor(),
                    battle,
                    p.path("position").asInt(),
                    UUID.fromString(p.path("optionId").asText()),
                    UUID.fromString(p.path("submissionId").asText()));
            case "battle.snapshot.request" -> service.snapshot(c.actor(), battle);
            default -> throw new IllegalArgumentException("UNKNOWN_COMMAND");
          };
      send(
          socket,
          switch (type) {
            case "queue.join" -> "queue.joined";
            case "queue.leave" -> "queue.left";
            case "battle.answer.submit" -> "battle.answer.accepted";
            case "heartbeat" -> "heartbeat.ack";
            default -> "battle.snapshot";
          },
          request,
          result);
    } catch (RuntimeException e) {
      send(
          socket,
          "error",
          request,
          Map.of(
              "code",
              e instanceof com.skillproof.backend.common.exception.ConflictException
                  ? e.getMessage()
                  : "COMMAND_REJECTED"));
    }
  }

  private void send(WebSocketSession s, String type, String correlation, Object payload)
      throws java.io.IOException {
    var out = new LinkedHashMap<String, Object>();
    out.put("type", type);
    out.put("eventId", UUID.randomUUID());
    out.put("serverTime", java.time.Instant.now());
    out.put("correlationId", correlation);
    out.put("payload", payload);
    if (payload instanceof Map<?, ?> map && map.get("battle") instanceof Map<?, ?> battle) {
      out.put("battleId", battle.get("id"));
      out.put("sequence", battle.get("sequence"));
    }
    if (payload instanceof Map<?, ?> map && map.containsKey("battleId")) {
      out.put("battleId", map.get("battleId"));
      if (map.containsKey("sequence")) out.put("sequence", map.get("sequence"));
    }
    synchronized (s) {
      if (s.isOpen()) s.sendMessage(new TextMessage(json.writeValueAsString(out)));
    }
  }

  @Override
  public void afterConnectionClosed(WebSocketSession socket, CloseStatus status) {
    var c = connections.remove(socket.getId());
    sockets.remove(socket.getId());
    if (c != null)
      try {
        service.disconnected(c, socket.getId());
      } catch (RuntimeException ignored) {
        /* Presence TTL will expire if Redis is unavailable. */
      }
  }

  @Scheduled(fixedDelay = 1000)
  public void broadcast() {
    try {
      service.tick();
    } catch (RuntimeException e) {
      org.slf4j.LoggerFactory.getLogger(getClass())
          .warn("Battle tick deferred: {}", e.getClass().getSimpleName());
      return;
    }
    for (var socket : sockets.values()) {
      try {
        var c = connections.get(socket.getId());
        service.authorize(c, socket.getId());
        UUID battle = (UUID) socket.getAttributes().get("battleId");
        for (var r : service.active(c.actor()))
          if (r.get("battle_id") != null) {
            battle = (UUID) r.get("battle_id");
            if (!battle.equals(socket.getAttributes().get("battleId"))) {
              socket.getAttributes().put("battleId", battle);
              send(socket, "match.found", null, Map.of("battleId", battle));
            }
          }
        if (battle != null) {
          var snapshot = service.snapshot(c.actor(), battle);
          @SuppressWarnings("unchecked")
          var state = (Map<String, Object>) snapshot.get("battle");
          boolean finished = "FINISHED".equals(state.get("status"));
          send(socket, finished ? "battle.finished" : "battle.snapshot", null, snapshot);
          if (finished) socket.getAttributes().remove("battleId");
        }
      } catch (Exception e) {
        try {
          socket.close(CloseStatus.POLICY_VIOLATION);
        } catch (Exception ignored) {
        }
      }
    }
  }
}

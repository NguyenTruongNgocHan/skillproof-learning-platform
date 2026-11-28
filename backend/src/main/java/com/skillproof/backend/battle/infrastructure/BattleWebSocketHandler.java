package com.skillproof.backend.battle.infrastructure;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.skillproof.backend.battle.application.BattleService;
import com.skillproof.backend.common.domain.BusinessException;
import com.skillproof.backend.identity.domain.AuthenticatedActor;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;

/** Authenticated WebSocket protocol adapter; battle state transitions remain in BattleService. */
@Component
public class BattleWebSocketHandler extends TextWebSocketHandler {
  private static final int MAX_MESSAGE_CHARS=16_384;
  private final ObjectMapper json;
  private final BattleService battles;
  private final BattleWebSocketSessionRegistry sessions;

  public BattleWebSocketHandler(ObjectMapper json,BattleService battles,BattleWebSocketSessionRegistry sessions) {
    this.json=json;this.battles=battles;this.sessions=sessions;
  }

  @Override
  public void afterConnectionEstablished(WebSocketSession session) throws Exception {
    AuthenticatedActor actor=actor(session);
    sessions.register(actor.userId(),session);
    battles.heartbeat(actor);
    send(session,"connected",null,Map.of("userId",actor.userId(),"serverTime",Instant.now().toString()));
  }

  @Override
  protected void handleTextMessage(WebSocketSession session,TextMessage message) throws Exception {
    AuthenticatedActor actor=actor(session);
    if(message.getPayloadLength()>MAX_MESSAGE_CHARS) {
      send(session,"error",null,Map.of("code","MESSAGE_TOO_LARGE","message","WebSocket message exceeds the allowed size"));
      session.close(CloseStatus.TOO_BIG_TO_PROCESS);return;
    }
    String requestId=null;
    try {
      JsonNode root=json.readTree(message.getPayload());
      requestId=root.path("requestId").asText(null);
      if(requestId==null||requestId.length()>64)throw BusinessException.badRequest("REQUEST_ID_REQUIRED","requestId is required");
      String type=root.path("type").asText("");
      JsonNode payload=root.path("payload");
      switch(type) {
        case "heartbeat" -> {
          battles.heartbeat(actor);
          send(session,"heartbeat.ack",requestId,Map.of("serverTime",Instant.now().toString()));
        }
        case "queue.join" -> joinQueue(session,actor,requestId,payload);
        case "queue.leave" -> leaveQueue(session,actor,requestId,payload);
        case "battle.snapshot.request" -> sendSnapshot(session,actor,requestId,uuid(payload,"battleId"));
        case "battle.ready" -> ready(session,actor,requestId,payload);
        case "battle.answer.submit" -> answer(session,actor,requestId,payload);
        case "battle.finish" -> finish(session,actor,requestId,uuid(payload,"battleId"));
        default -> throw BusinessException.badRequest("UNKNOWN_WS_COMMAND","Unsupported WebSocket command");
      }
    } catch(BusinessException exception) {
      send(session,"error",requestId,Map.of("code",exception.code(),"message",exception.getMessage()));
    } catch(IllegalArgumentException exception) {
      send(session,"error",requestId,Map.of("code","INVALID_MESSAGE","message","WebSocket command payload is invalid"));
    } catch(Exception exception) {
      send(session,"error",requestId,Map.of("code","REALTIME_COMMAND_FAILED","message","Realtime command could not be completed"));
    }
  }

  @Override
  public void afterConnectionClosed(WebSocketSession session,CloseStatus status) {
    Object raw=session.getAttributes().get(BattleWebSocketHandshakeInterceptor.ACTOR_ATTRIBUTE);
    if(raw instanceof AuthenticatedActor actor) {
      sessions.remove(actor.userId(),session);
      if(!sessions.hasOpenConnections(actor.userId()))battles.disconnected(actor);
    }
  }

  @Override
  public void handleTransportError(WebSocketSession session,Throwable exception) throws Exception {
    Object raw=session.getAttributes().get(BattleWebSocketHandshakeInterceptor.ACTOR_ATTRIBUTE);
    if(raw instanceof AuthenticatedActor actor) {
      sessions.remove(actor.userId(),session);
      if(!sessions.hasOpenConnections(actor.userId()))battles.disconnected(actor);
    }
    if(session.isOpen())session.close(CloseStatus.SERVER_ERROR);
  }

  private void joinQueue(WebSocketSession session,AuthenticatedActor actor,String requestId,JsonNode payload) throws Exception {
    Map<String,Object> command=new LinkedHashMap<>();
    command.put("mode",payload.path("mode").asText("RANKED"));
    if(payload.hasNonNull("skillId"))command.put("skillId",payload.get("skillId").asText());
    Map<String,Object> result=battles.enqueue(actor,command);
    send(session,"queue.joined",requestId,result);
    Object rawBattleId=result.get("battleId");
    if(rawBattleId instanceof UUID battleId)broadcastSnapshot(actor,battleId,requestId);
  }

  private void leaveQueue(WebSocketSession session,AuthenticatedActor actor,String requestId,JsonNode payload) throws Exception {
    UUID entry=uuid(payload,"queueEntryId");
    battles.cancel(actor,entry);
    send(session,"queue.left",requestId,Map.of("queueEntryId",entry,"status","CANCELLED"));
  }

  private void sendSnapshot(WebSocketSession session,AuthenticatedActor actor,String requestId,UUID battleId) throws Exception {
    send(session,"battle.snapshot",requestId,battles.state(actor,battleId));
  }

  private void answer(WebSocketSession session,AuthenticatedActor actor,String requestId,JsonNode payload) throws Exception {
    UUID battleId=uuid(payload,"battleId"),questionId=uuid(payload,"questionId");
    List<String> choices=new ArrayList<>();
    JsonNode selected=payload.path("selectedOptionIds");
    if(!selected.isArray())throw BusinessException.badRequest("OPTIONS_REQUIRED","selectedOptionIds must be an array");
    selected.forEach(node->choices.add(node.asText()));
    Map<String,Object> command=new LinkedHashMap<>();command.put("selectedOptionIds",choices);
    if(payload.has("responseMs"))command.put("responseMs",payload.get("responseMs").asLong());
    battles.answer(actor,battleId,questionId,command);
    Map<String,Object> event=Map.of("battleId",battleId,"questionId",questionId,"userId",actor.userId());
    broadcastToBattle(actor,battleId,"battle.answer.accepted",requestId,event);
    broadcastSnapshot(actor,battleId,requestId);
  }

  private void ready(WebSocketSession session,AuthenticatedActor actor,String requestId,JsonNode payload) throws Exception {
    UUID battleId=uuid(payload,"battleId");
    Map<String,Object> snapshot=battles.ready(actor,battleId);
    send(session,"battle.ready.accepted",requestId,Map.of("battleId",battleId,
        "allParticipantsReady",Boolean.TRUE.equals(snapshot.get("allParticipantsReady"))));
    broadcastSnapshot(actor,battleId,requestId);
  }

  private void finish(WebSocketSession session,AuthenticatedActor actor,String requestId,UUID battleId) throws Exception {
    Map<String,Object> result=battles.finish(actor,battleId);
    if("COMPLETED".equals(result.get("status"))) {
      Map<String,Object> event=new LinkedHashMap<>(result);
      event.put("battle",battles.state(actor,battleId));
      broadcastToBattle(actor,battleId,"battle.finished",requestId,event);
    }
    else send(session,"battle.finish.waiting",requestId,result);
  }

  private void broadcastSnapshot(AuthenticatedActor actor,UUID battleId,String requestId) throws Exception {
    Map<String,Object> state=battles.state(actor,battleId);
    @SuppressWarnings("unchecked") List<Map<String,Object>> participants=(List<Map<String,Object>>)state.get("participants");
    String payload=encode(envelope("battle.snapshot",requestId,state));
    for(Map<String,Object> participant:participants) {
      Object id=participant.get("user_id");if(id instanceof UUID userId)sessions.send(userId,payload);
    }
  }

  private void broadcastToBattle(AuthenticatedActor actor,UUID battleId,String type,String requestId,Map<String,Object> payload) throws Exception {
    Map<String,Object> state=battles.state(actor,battleId);
    @SuppressWarnings("unchecked") List<Map<String,Object>> participants=(List<Map<String,Object>>)state.get("participants");
    String encoded=encode(envelope(type,requestId,payload));
    for(Map<String,Object> participant:participants) {
      Object id=participant.get("user_id");if(id instanceof UUID userId)sessions.send(userId,encoded);
    }
  }

  private AuthenticatedActor actor(WebSocketSession session) {
    Object value=session.getAttributes().get(BattleWebSocketHandshakeInterceptor.ACTOR_ATTRIBUTE);
    if(value instanceof AuthenticatedActor authenticated)return authenticated;
    throw new IllegalStateException("WebSocket session has no authenticated actor");
  }

  private UUID uuid(JsonNode payload,String key) {
    try { return UUID.fromString(payload.path(key).asText()); }
    catch(IllegalArgumentException exception) { throw BusinessException.badRequest("INVALID_"+key.toUpperCase(),key+" must be a UUID"); }
  }

  private void send(WebSocketSession session,String type,String requestId,Object payload) throws Exception {
    if(session.isOpen())synchronized(session){session.sendMessage(new TextMessage(encode(envelope(type,requestId,payload))));}
  }

  private Map<String,Object> envelope(String type,String requestId,Object payload) {
    Map<String,Object> result=new LinkedHashMap<>();result.put("type",type);result.put("requestId",requestId);
    result.put("eventId",UUID.randomUUID().toString());result.put("serverTime",Instant.now().toString());result.put("payload",payload);return result;
  }

  private String encode(Object value) { try{return json.writeValueAsString(value);}catch(Exception exception){throw new IllegalStateException("Could not encode WebSocket event",exception);} }
}

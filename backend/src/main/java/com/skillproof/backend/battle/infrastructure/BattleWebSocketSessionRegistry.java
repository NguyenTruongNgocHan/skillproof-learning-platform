package com.skillproof.backend.battle.infrastructure;

import java.io.IOException;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;

/** Tracks connected sockets by account so battle events reach both participants. */
@Component
public class BattleWebSocketSessionRegistry {
  private final ConcurrentHashMap<UUID,Set<WebSocketSession>> sessions=new ConcurrentHashMap<>();

  public void register(UUID userId,WebSocketSession session) {
    sessions.computeIfAbsent(userId,ignored->ConcurrentHashMap.newKeySet()).add(session);
  }

  public void remove(UUID userId,WebSocketSession session) {
    Set<WebSocketSession> userSessions=sessions.get(userId);
    if(userSessions==null)return;
    userSessions.remove(session);
    if(userSessions.isEmpty())sessions.remove(userId,userSessions);
  }

  public boolean send(UUID userId,String message) {
    Set<WebSocketSession> userSessions=sessions.get(userId);
    if(userSessions==null)return false;
    boolean delivered=false;
    for(WebSocketSession session:userSessions) {
      if(!session.isOpen()){remove(userId,session);continue;}
      try { synchronized(session){session.sendMessage(new TextMessage(message));} delivered=true; }
      catch(IOException exception){try{session.close();}catch(IOException ignored){} remove(userId,session);}
    }
    return delivered;
  }

  public boolean hasOpenConnections(UUID userId) {
    Set<WebSocketSession> userSessions = sessions.get(userId);
    if (userSessions == null) return false;
    userSessions.removeIf(session -> !session.isOpen());
    if (userSessions.isEmpty()) {
      sessions.remove(userId, userSessions);
      return false;
    }
    return true;
  }
}

package com.skillproof.backend.realtime.infrastructure;

import com.skillproof.backend.realtime.contract.RealtimeTransport;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.socket.config.annotation.*;

@Configuration
@EnableWebSocket
public class BattleWebSocketConfig implements WebSocketConfigurer {
  private final BattleWebSocket handler;
  private final String origin;

  public BattleWebSocketConfig(
      BattleWebSocket h, @Value("${skillproof.cors.allowed-origin}") String o) {
    handler = h;
    origin = o;
  }

  public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
    registry.addHandler(handler, RealtimeTransport.PATH).setAllowedOrigins(origin);
  }
}

package com.skillproof.backend.config;

import com.skillproof.backend.battle.infrastructure.BattleWebSocketHandshakeInterceptor;
import com.skillproof.backend.battle.infrastructure.BattleWebSocketHandler;
import java.util.Arrays;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;

/** Registers the authenticated battle transport separately from REST controllers. */
@Configuration
@EnableWebSocket
public class BattleWebSocketConfig implements WebSocketConfigurer {
  private final BattleWebSocketHandler handler;
  private final BattleWebSocketHandshakeInterceptor handshake;
  private final String[] allowedOrigins;

  public BattleWebSocketConfig(BattleWebSocketHandler handler,BattleWebSocketHandshakeInterceptor handshake,
      @Value("${app.cors.allowed-origins:http://localhost:5173}") String configuredOrigins) {
    this.handler=handler;this.handshake=handshake;
    this.allowedOrigins=Arrays.stream(configuredOrigins.split(",")).map(String::trim).filter(s->!s.isBlank()).toArray(String[]::new);
  }

  @Override
  public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
    registry.addHandler(handler,"/ws/realtime").addInterceptors(handshake).setAllowedOrigins(allowedOrigins);
  }
}

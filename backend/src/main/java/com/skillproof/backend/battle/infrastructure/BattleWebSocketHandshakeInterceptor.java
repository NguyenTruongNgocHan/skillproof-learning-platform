package com.skillproof.backend.battle.infrastructure;

import com.skillproof.backend.realtime.application.RealtimeTicketService;
import com.skillproof.backend.identity.domain.AccountStatus;
import com.skillproof.backend.identity.domain.AuthenticatedActor;
import com.skillproof.backend.identity.domain.UserRole;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.server.HandshakeInterceptor;

/** Consumes a one-time ticket and rechecks account status at handshake time. */
@Component
public class BattleWebSocketHandshakeInterceptor implements HandshakeInterceptor {
  public static final String ACTOR_ATTRIBUTE="authenticatedActor";
  private final RealtimeTicketService tickets;
  private final JdbcTemplate jdbc;

  public BattleWebSocketHandshakeInterceptor(RealtimeTicketService tickets,JdbcTemplate jdbc) {
    this.tickets=tickets;this.jdbc=jdbc;
  }

  @Override
  public boolean beforeHandshake(ServerHttpRequest request,ServerHttpResponse response,
      WebSocketHandler handler,java.util.Map<String,Object> attributes) {
    String ticket=queryValue(request.getURI().getRawQuery(),"ticket");
    UUID userId;
    try { userId=tickets.consume(ticket); }
    catch(com.skillproof.backend.common.domain.BusinessException exception) { return false; }
    if(userId==null)return false;
    var accounts=jdbc.query("select id,email,role,status from user_account where id=?",
        (rs,row)->new AuthenticatedActor(rs.getObject("id",UUID.class),null,rs.getString("email"),
            UserRole.valueOf(rs.getString("role")),AccountStatus.valueOf(rs.getString("status"))),userId);
    if(accounts.isEmpty()||accounts.getFirst().status()!=AccountStatus.ACTIVE)return false;
    attributes.put(ACTOR_ATTRIBUTE,accounts.getFirst());
    return true;
  }

  @Override public void afterHandshake(ServerHttpRequest request,ServerHttpResponse response,
      WebSocketHandler handler,Exception exception) { }

  private String queryValue(String query,String name) {
    if(query==null||query.isBlank())return null;
    for(String pair:query.split("&")) {
      int separator=pair.indexOf('=');
      if(separator<0)continue;
      String key=URLDecoder.decode(pair.substring(0,separator),StandardCharsets.UTF_8);
      if(name.equals(key))return URLDecoder.decode(pair.substring(separator+1),StandardCharsets.UTF_8);
    }
    return null;
  }
}

package com.skillproof.backend.security;

import com.auth0.jwt.exceptions.JWTVerificationException;
import com.skillproof.backend.identity.domain.AccountStatus;
import com.skillproof.backend.identity.domain.AuthenticatedActor;
import com.skillproof.backend.identity.infrastructure.IdentityJdbcRepository;
import com.skillproof.backend.identity.infrastructure.JwtAccessTokenIssuer;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import java.util.UUID;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {
  private final JwtAccessTokenIssuer tokens;
  private final IdentityJdbcRepository accounts;
  public JwtAuthenticationFilter(JwtAccessTokenIssuer tokens, IdentityJdbcRepository accounts) {
    this.tokens = tokens; this.accounts = accounts;
  }

  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain chain)
      throws ServletException, IOException {
    String authorization = request.getHeader("Authorization");
    if (authorization != null && authorization.startsWith("Bearer ")) {
      authenticate(authorization.substring(7));
    }
    chain.doFilter(request, response);
  }

  private void authenticate(String encodedToken) {
    try {
      var decoded = tokens.verify(encodedToken);
      UUID userId = UUID.fromString(decoded.getSubject());
      UUID sessionId = UUID.fromString(decoded.getClaim("sid").asString());
      var account = accounts.byId(userId).orElse(null);
      if (account == null || account.status() != AccountStatus.ACTIVE
          || !accounts.activeSession(sessionId, userId)) {
        return;
      }
      var actor = new AuthenticatedActor(
          userId, sessionId, account.email(), account.role(), account.status());
      var authentication = new UsernamePasswordAuthenticationToken(
          actor, null, List.of(new SimpleGrantedAuthority("ROLE_" + account.role().name())));
      SecurityContextHolder.getContext().setAuthentication(authentication);
      accounts.touchSession(sessionId);
    } catch (JWTVerificationException | IllegalArgumentException ignored) {
      SecurityContextHolder.clearContext();
    }
  }
}

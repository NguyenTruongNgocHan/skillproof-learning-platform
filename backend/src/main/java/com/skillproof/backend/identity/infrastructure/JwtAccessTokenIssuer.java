package com.skillproof.backend.identity.infrastructure;

import com.auth0.jwt.JWT;
import com.auth0.jwt.algorithms.Algorithm;
import com.auth0.jwt.interfaces.DecodedJWT;
import com.skillproof.backend.identity.application.AccessTokenIssuer;
import com.skillproof.backend.identity.domain.AuthenticatedActor;
import java.time.Instant;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class JwtAccessTokenIssuer implements AccessTokenIssuer {
  private final Algorithm algorithm;
  private final String issuer;
  private final long ttlSeconds;

  public JwtAccessTokenIssuer(
      @Value("${security.jwt.secret}") String secret,
      @Value("${security.jwt.issuer:skillproof}") String issuer,
      @Value("${security.jwt.access-ttl-seconds:900}") long ttlSeconds) {
    if (secret.length() < 32) {
      throw new IllegalArgumentException("security.jwt.secret must be at least 32 characters");
    }
    if (ttlSeconds < 1) throw new IllegalArgumentException("JWT TTL must be positive");
    this.algorithm = Algorithm.HMAC256(secret);
    this.issuer = issuer;
    this.ttlSeconds = ttlSeconds;
  }

  @Override
  public IssuedAccessToken issue(AuthenticatedActor actor) {
    Instant now = Instant.now();
    Instant expiresAt = now.plusSeconds(ttlSeconds);
    String token = JWT.create()
        .withIssuer(issuer)
        .withSubject(actor.userId().toString())
        .withClaim("sid", actor.sessionId().toString())
        .withClaim("role", actor.role().name())
        .withIssuedAt(now)
        .withExpiresAt(expiresAt)
        .sign(algorithm);
    return new IssuedAccessToken(token, expiresAt);
  }

  public DecodedJWT verify(String value) {
    return JWT.require(algorithm).withIssuer(issuer).build().verify(value);
  }
}

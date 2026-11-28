package com.skillproof.backend.identity.infrastructure;

import com.skillproof.backend.identity.application.AuthTokenStore;
import com.skillproof.backend.identity.domain.TokenType;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class AuthTokenJdbcRepository implements AuthTokenStore {
  private final JdbcTemplate jdbc;
  public AuthTokenJdbcRepository(JdbcTemplate jdbc) { this.jdbc = jdbc; }

  @Override
  public UUID insertOneTime(UUID userId, TokenType type, String hash, Instant expiresAt) {
    return jdbc.queryForObject(
        "insert into auth_token(user_account_id,token_type,token_hash,expires_at) "
            + "values(?,?,?,?) returning id",
        UUID.class, userId, type.name(), hash, Timestamp.from(expiresAt));
  }

  @Override
  public Optional<UUID> consumeOneTime(TokenType type, String hash) {
    return jdbc.query(
        "update auth_token set consumed_at=now() where id=(select id from auth_token "
            + "where token_type=? and token_hash=? and consumed_at is null and revoked_at is null "
            + "and expires_at>now() for update) returning user_account_id",
        rs -> rs.next() ? Optional.of(rs.getObject(1, UUID.class)) : Optional.empty(), type.name(), hash);
  }

  @Override
  public UUID insertRefresh(UUID userId, UUID sessionId, UUID familyId, String hash, Instant expiresAt) {
    return jdbc.queryForObject(
        "insert into auth_token(user_account_id,session_id,token_type,token_hash,family_id,expires_at) "
            + "values(?,?,'REFRESH',?,?,?) returning id",
        UUID.class, userId, sessionId, hash, familyId, Timestamp.from(expiresAt));
  }

  @Override
  public Optional<AuthTokenStore.RefreshToken> findKnown(String hash) {
    return jdbc.query(
        "select id,user_account_id,session_id,family_id,expires_at from auth_token "
            + "where token_hash=? and token_type='REFRESH'",
        rs -> rs.next() ? Optional.of(new AuthTokenStore.RefreshToken(
            rs.getObject(1, UUID.class), rs.getObject(2, UUID.class), rs.getObject(3, UUID.class),
            rs.getObject(4, UUID.class), rs.getTimestamp(5).toInstant())) : Optional.empty(), hash);
  }

  @Override
  public Optional<AuthTokenStore.RefreshToken> findActive(String hash) {
    return jdbc.query(
        "select id,user_account_id,session_id,family_id,expires_at from auth_token "
            + "where token_hash=? and token_type='REFRESH' and revoked_at is null "
            + "and consumed_at is null and expires_at>now()",
        rs -> rs.next() ? Optional.of(new AuthTokenStore.RefreshToken(
            rs.getObject(1, UUID.class), rs.getObject(2, UUID.class), rs.getObject(3, UUID.class),
            rs.getObject(4, UUID.class), rs.getTimestamp(5).toInstant())) : Optional.empty(), hash);
  }

  @Override
  public void revokeFamily(UUID familyId) {
    jdbc.update(
        "update auth_token set revoked_at=coalesce(revoked_at,now()) "
            + "where family_id=? and token_type='REFRESH'", familyId);
  }

  @Override
  public boolean consumeAndReplace(UUID oldTokenId, UUID newTokenId) {
    return jdbc.update(
        "update auth_token set consumed_at=now(),replaced_by_id=? "
            + "where id=? and consumed_at is null and revoked_at is null", newTokenId, oldTokenId) == 1;
  }
}

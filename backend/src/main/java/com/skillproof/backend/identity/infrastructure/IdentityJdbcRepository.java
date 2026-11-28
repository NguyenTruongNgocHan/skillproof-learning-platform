package com.skillproof.backend.identity.infrastructure;

import com.skillproof.backend.common.domain.BusinessException;
import com.skillproof.backend.identity.application.IdentityStore;
import com.skillproof.backend.identity.application.OAuthIdentityStore;
import com.skillproof.backend.operations.application.AdminAccountStore;
import com.skillproof.backend.identity.domain.AccountStatus;
import com.skillproof.backend.identity.domain.UserRole;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class IdentityJdbcRepository implements IdentityStore, AdminAccountStore, OAuthIdentityStore {
  private final JdbcTemplate jdbc;
  public IdentityJdbcRepository(JdbcTemplate jdbc) { this.jdbc = jdbc; }

  @Override
  public Optional<IdentityStore.Account> byEmail(String email) {
    return jdbc.query(
        "select id,email,password_hash,display_name,role,status,failed_login_count,locked_until "
            + "from user_account where lower(btrim(email))=lower(btrim(?))",
        rs -> rs.next() ? Optional.of(map(rs)) : Optional.empty(), email);
  }

  @Override
  public Optional<IdentityStore.Account> byId(UUID id) {
    return jdbc.query(
        "select id,email,password_hash,display_name,role,status,failed_login_count,locked_until "
            + "from user_account where id=?",
        rs -> rs.next() ? Optional.of(map(rs)) : Optional.empty(), id);
  }

  private IdentityStore.Account map(ResultSet rs) throws SQLException {
    Timestamp lockedUntil = rs.getTimestamp("locked_until");
    return new IdentityStore.Account(
        rs.getObject("id", UUID.class), rs.getString("email"), rs.getString("password_hash"),
        rs.getString("display_name"), UserRole.valueOf(rs.getString("role")),
        AccountStatus.valueOf(rs.getString("status")), rs.getInt("failed_login_count"),
        lockedUntil == null ? null : lockedUntil.toInstant());
  }

  @Override
  public IdentityStore.Account resolveOrCreateGoogleAccount(String subject, String email, String displayName) {
    var linked = jdbc.query(
        "select user_account_id from oauth_account where provider='GOOGLE' and provider_subject=?",
        rs -> rs.next() ? rs.getObject(1, UUID.class) : null, subject);
    if (linked != null) return byId(linked).orElseThrow(() -> BusinessException.unauthorized("OAUTH_ACCOUNT_MISSING", "Linked account no longer exists"));

    IdentityStore.Account account = byEmail(email).orElse(null);
    if (account == null) {
      String safeName = displayName == null ? "" : displayName.trim();
      if (safeName.length() < 2) safeName = email.substring(0, Math.min(email.indexOf('@'), 100));
      if (safeName.length() > 100) safeName = safeName.substring(0, 100);
      UUID id = jdbc.queryForObject(
          "insert into user_account(email,display_name,role,status,email_verified_at) values(lower(btrim(?)),?,'LEARNER','ACTIVE',now()) returning id",
          UUID.class, email, safeName);
      account = byId(id).orElseThrow();
    } else if (account.status() == AccountStatus.PENDING_VERIFICATION) {
      verifyEmail(account.id());
      account = byId(account.id()).orElseThrow();
    }
    if (account.status() != AccountStatus.ACTIVE) {
      throw BusinessException.forbidden("ACCOUNT_NOT_ACTIVE", "This account cannot sign in through OAuth");
    }
    Boolean providerAlreadyLinked = jdbc.queryForObject(
        "select exists(select 1 from oauth_account where user_account_id=? and provider='GOOGLE')",
        Boolean.class, account.id());
    if (Boolean.TRUE.equals(providerAlreadyLinked)) {
      throw BusinessException.conflict("OAUTH_PROVIDER_ALREADY_LINKED", "Another Google account is already linked to this user");
    }
    jdbc.update("insert into oauth_account(user_account_id,provider,provider_subject,provider_email) values(?,'GOOGLE',?,?)",
        account.id(), subject, email);
    return account;
  }

  @Override
  public UUID create(String email, String hash, String displayName) {
    return jdbc.queryForObject(
        "insert into user_account(email,password_hash,display_name,role,status) "
            + "values(lower(btrim(?)),?,?,'LEARNER','PENDING_VERIFICATION') returning id",
        UUID.class, email, hash, displayName);
  }

  @Override
  public UUID createSession(UUID userId, String userAgent, String ip, Instant expiresAt) {
    return jdbc.queryForObject(
        "insert into auth_session(user_account_id,user_agent,ip_address,expires_at) "
            + "values(?,?,cast(? as inet),?) returning id",
        UUID.class, userId, userAgent, ip, Timestamp.from(expiresAt));
  }

  @Override
  public void unlockIfExpired(UUID userId) {
    jdbc.update(
        "update user_account set status=case when email_verified_at is null then "
            + "'PENDING_VERIFICATION' else 'ACTIVE' end,locked_until=null,failed_login_count=0 "
            + "where id=? and status='LOCKED' and locked_until is not null and locked_until<=now()",
        userId);
  }

  @Override
  public void updateLoginSuccess(UUID userId) {
    jdbc.update(
        "update user_account set failed_login_count=0,locked_until=null,last_login_at=now() where id=?",
        userId);
  }

  @Override
  public void updateLoginFailure(UUID userId, int count, Instant lockedUntil) {
    Timestamp locked = lockedUntil == null ? null : Timestamp.from(lockedUntil);
    jdbc.update(
        "update user_account set failed_login_count=?,locked_until=?,status=case when ? is null "
            + "then status else 'LOCKED' end where id=?",
        count, locked, locked, userId);
  }

  @Override
  public boolean activeSession(UUID sessionId, UUID userId) {
    Boolean active = jdbc.queryForObject(
        "select exists(select 1 from auth_session s join user_account u "
            + "on u.id=s.user_account_id where s.id=? and s.user_account_id=? "
            + "and s.revoked_at is null and s.expires_at>now() and u.status='ACTIVE')",
        Boolean.class, sessionId, userId);
    return Boolean.TRUE.equals(active);
  }

  @Override
  public void revokeSession(UUID sessionId, UUID userId) {
    jdbc.update(
        "update auth_session set revoked_at=coalesce(revoked_at,now()) "
            + "where id=? and user_account_id=?", sessionId, userId);
    jdbc.update(
        "update auth_token set revoked_at=coalesce(revoked_at,now()) "
            + "where session_id=? and user_account_id=? and token_type='REFRESH'", sessionId, userId);
  }

  @Override
  public void touchSession(UUID sessionId) {
    jdbc.update("update auth_session set last_seen_at=now() where id=? and revoked_at is null", sessionId);
  }

  @Override
  public void updatePassword(UUID userId, String hash) {
    jdbc.update("update user_account set password_hash=? where id=?", hash, userId);
  }

  @Override
  public void revokeAllSessions(UUID userId) {
    jdbc.update(
        "update auth_session set revoked_at=coalesce(revoked_at,now()) where user_account_id=?", userId);
    jdbc.update(
        "update auth_token set revoked_at=coalesce(revoked_at,now()) where user_account_id=?", userId);
  }

  @Override
  public void lockBootstrapWindow() { jdbc.execute("select pg_advisory_xact_lock(73105001)"); }

  @Override
  public int activeAdminCount() {
    return jdbc.queryForObject(
        "select count(*) from user_account where role='ADMIN' and status='ACTIVE'", Integer.class);
  }

  @Override
  public boolean promoteFirstVerifiedActiveAccount(String email) {
    return jdbc.update(
        "update user_account set role='ADMIN' where lower(btrim(email))=lower(btrim(?)) "
            + "and status='ACTIVE' and email_verified_at is not null and not exists "
            + "(select 1 from user_account where role='ADMIN' and status='ACTIVE')", email) == 1;
  }

  @Override
  public boolean isVerified(UUID userId) {
    Boolean verified = jdbc.queryForObject(
        "select exists(select 1 from user_account where id=? and email_verified_at is not null)",
        Boolean.class, userId);
    return Boolean.TRUE.equals(verified);
  }

  @Override
  public void changeRole(UUID userId, String role) {
    if (jdbc.update("update user_account set role=? where id=?", role, userId) == 0) {
      throw BusinessException.notFound("ACCOUNT_NOT_FOUND", "Account was not found");
    }
  }

  @Override
  public void changeStatus(UUID userId, String status) {
    if (jdbc.update(
        "update user_account set status=?,failed_login_count=0,locked_until=null where id=?",
        status, userId) == 0) {
      throw BusinessException.notFound("ACCOUNT_NOT_FOUND", "Account was not found");
    }
  }

  @Override
  public void verifyEmail(UUID userId) {
    jdbc.update(
        "update user_account set email_verified_at=coalesce(email_verified_at,now()),status='ACTIVE' "
            + "where id=? and status='PENDING_VERIFICATION'", userId);
  }

  @Override
  public void audit(UUID userId, String type, String outcome, String subject, String ip, String userAgent) {
    jdbc.update(
        "insert into security_audit_event(user_account_id,event_type,outcome,subject,ip_address,user_agent) "
            + "values(?,?,?, ?,cast(? as inet),?)",
        userId, type, outcome, subject, ip, userAgent);
  }
}

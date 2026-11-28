package com.skillproof.backend.identity.application;

import com.skillproof.backend.common.domain.BusinessException;
import com.skillproof.backend.identity.api.AuthDtos;
import com.skillproof.backend.identity.domain.AccountStatus;
import com.skillproof.backend.identity.domain.AuthenticatedActor;
import com.skillproof.backend.identity.domain.UserRole;
import com.skillproof.backend.identity.domain.TokenType;
import com.skillproof.backend.identity.infrastructure.oauth.GoogleIdentityProvider;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {
  private final IdentityStore identity;
  private final OAuthIdentityStore oauthAccounts;
  private final GoogleIdentityProvider google;
  private final AuthTokenStore tokens;
  private final PasswordHasher passwords;
  private final RefreshSecretCodec secrets;
  private final AccessTokenIssuer jwt;
  private final long refreshTtlDays;
  private final int maxFailures;
  private final ApplicationEventPublisher events;

  public AuthService(
      IdentityStore identity,
      OAuthIdentityStore oauthAccounts,
      GoogleIdentityProvider google,
      AuthTokenStore tokens,
      PasswordHasher passwords,
      RefreshSecretCodec secrets,
      AccessTokenIssuer jwt,
      ApplicationEventPublisher events,
      @Value("${security.jwt.refresh-ttl-days:30}") long refreshTtlDays,
      @Value("${security.login.max-failures:8}") int maxFailures) {
    this.identity = identity;
    this.oauthAccounts = oauthAccounts;
    this.google = google;
    this.tokens = tokens;
    this.passwords = passwords;
    this.secrets = secrets;
    this.jwt = jwt;
    this.refreshTtlDays = refreshTtlDays;
    this.maxFailures = maxFailures;
    this.events = events;
    if (refreshTtlDays < 1 || maxFailures < 1) {
      throw new IllegalArgumentException("Refresh TTL and login failure limit must be positive");
    }
  }

  @Transactional
  public AuthDtos.AuthResponse register(AuthDtos.RegisterRequest request, String userAgent, String ip) {
    if (identity.byEmail(request.email()).isPresent()) {
      throw BusinessException.conflict("EMAIL_IN_USE", "An account with this email already exists");
    }
    UUID userId = identity.create(
        request.email(), passwords.hash(request.password()), request.displayName().trim());
    String rawToken = secrets.generate();
    tokens.insertOneTime(
        userId, TokenType.EMAIL_VERIFICATION, secrets.hash(rawToken), Instant.now().plus(Duration.ofHours(24)));
    identity.audit(userId, "ACCOUNT_REGISTERED", "SUCCESS", request.email(), ip, userAgent);
    events.publishEvent(new VerificationRequested(userId, request.email(), rawToken));
    return new AuthDtos.AuthResponse(
        null, null, "Bearer", null, userId, UserRole.LEARNER.name(),
        AccountStatus.PENDING_VERIFICATION.name());
  }

  @Transactional(noRollbackFor = BusinessException.class)
  public AuthDtos.AuthResponse login(AuthDtos.LoginRequest request, String userAgent, String ip) {
    var account = identity.byEmail(request.email())
        .orElseThrow(() -> invalidCredentials());
    identity.unlockIfExpired(account.id());
    account = identity.byId(account.id()).orElseThrow(() -> invalidCredentials());

    Instant now = Instant.now();
    if (account.lockedUntil() != null && account.lockedUntil().isAfter(now)) {
      throw BusinessException.unauthorized("ACCOUNT_LOCKED", "Account is temporarily locked");
    }
    if (account.status() != AccountStatus.ACTIVE) {
      throw BusinessException.forbidden(
          "ACCOUNT_NOT_ACTIVE", "Verify the email address before signing in");
    }
    if (account.passwordHash() == null || !passwords.matches(request.password(), account.passwordHash())) {
      int failures = account.failedLoginCount() + 1;
      Instant lockedUntil = failures >= maxFailures ? now.plus(Duration.ofMinutes(15)) : null;
      identity.updateLoginFailure(account.id(), Math.min(failures, maxFailures), lockedUntil);
      identity.audit(account.id(), "LOGIN", "FAILURE", request.email(), ip, userAgent);
      throw invalidCredentials();
    }

    identity.updateLoginSuccess(account.id());
    UUID sessionId = identity.createSession(
        account.id(), userAgent, ip, now.plus(Duration.ofDays(refreshTtlDays)));
    identity.audit(account.id(), "LOGIN", "SUCCESS", request.email(), ip, userAgent);
    return issue(account, sessionId, UUID.randomUUID());
  }

  @Transactional
  public AuthDtos.AuthResponse loginGoogle(String idToken, String userAgent, String ip) {
    GoogleIdentityProvider.GoogleProfile profile = google.verify(idToken);
    IdentityStore.Account account = oauthAccounts.resolveOrCreateGoogleAccount(
        profile.subject(), profile.email(), profile.displayName());
    if (account.status() != AccountStatus.ACTIVE) {
      throw BusinessException.forbidden("ACCOUNT_NOT_ACTIVE", "An active account is required");
    }
    Instant now = Instant.now();
    identity.updateLoginSuccess(account.id());
    UUID sessionId = identity.createSession(
        account.id(), userAgent, ip, now.plus(Duration.ofDays(refreshTtlDays)));
    identity.audit(account.id(), "OAUTH_LOGIN", "SUCCESS", "GOOGLE", ip, userAgent);
    return issue(account, sessionId, UUID.randomUUID());
  }

  @Transactional(noRollbackFor = BusinessException.class)
  public AuthDtos.AuthResponse refresh(String rawRefreshToken) {
    String tokenHash = secrets.hash(rawRefreshToken);
    var activeToken = tokens.findActive(tokenHash);
    if (activeToken.isEmpty()) {
      var knownToken = tokens.findKnown(tokenHash);
      if (knownToken.isPresent()) {
        var replay = knownToken.get();
        tokens.revokeFamily(replay.familyId());
        identity.revokeSession(replay.sessionId(), replay.userId());
        identity.audit(replay.userId(), "REFRESH_REUSE_DETECTED", "FAILURE", null, null, null);
        throw BusinessException.unauthorized(
            "REFRESH_REUSE_DETECTED", "Refresh token reuse detected; session revoked");
      }
      throw BusinessException.unauthorized("INVALID_REFRESH_TOKEN", "Refresh token is invalid or expired");
    }

    var token = activeToken.get();
    if (!identity.activeSession(token.sessionId(), token.userId())) {
      throw BusinessException.unauthorized("SESSION_REVOKED", "Session is no longer active");
    }
    var account = identity.byId(token.userId())
        .orElseThrow(() -> BusinessException.unauthorized("ACCOUNT_MISSING", "Account no longer exists"));

    String replacement = secrets.generate();
    UUID replacementId = tokens.insertRefresh(
        account.id(), token.sessionId(), token.familyId(), secrets.hash(replacement),
        Instant.now().plus(Duration.ofDays(refreshTtlDays)));
    if (!tokens.consumeAndReplace(token.id(), replacementId)) {
      tokens.revokeFamily(token.familyId());
      identity.revokeSession(token.sessionId(), token.userId());
      throw BusinessException.unauthorized(
          "REFRESH_REUSE_DETECTED", "Refresh token reuse detected; session revoked");
    }

    identity.touchSession(token.sessionId());
    var access = jwt.issue(new AuthenticatedActor(
        account.id(), token.sessionId(), account.email(), account.role(), account.status()));
    return new AuthDtos.AuthResponse(
        access.token(), replacement, "Bearer", access.expiresAt(), account.id(),
        account.role().name(), account.status().name());
  }

  @Transactional
  public void requestPasswordReset(String email) {
    identity.byEmail(email)
        .filter(account -> account.status() == AccountStatus.ACTIVE)
        .ifPresent(account -> {
          String rawToken = secrets.generate();
          tokens.insertOneTime(
              account.id(), TokenType.PASSWORD_RESET, secrets.hash(rawToken),
              Instant.now().plus(Duration.ofMinutes(30)));
          events.publishEvent(new PasswordResetRequested(account.id(), account.email(), rawToken));
        });
  }

  @Transactional
  public void resetPassword(String rawToken, String newPassword) {
    UUID userId = tokens.consumeOneTime(TokenType.PASSWORD_RESET, secrets.hash(rawToken))
        .orElseThrow(() -> BusinessException.badRequest(
            "INVALID_RESET_TOKEN", "Password reset token is invalid or expired"));
    identity.updatePassword(userId, passwords.hash(newPassword));
    identity.revokeAllSessions(userId);
    identity.audit(userId, "PASSWORD_RESET", "SUCCESS", null, null, null);
  }

  @Transactional
  public void verify(String rawToken) {
    UUID userId = tokens.consumeOneTime(TokenType.EMAIL_VERIFICATION, secrets.hash(rawToken))
        .orElseThrow(() -> BusinessException.badRequest(
            "INVALID_VERIFICATION_TOKEN", "Verification token is invalid or expired"));
    identity.verifyEmail(userId);
    identity.audit(userId, "EMAIL_VERIFIED", "SUCCESS", null, null, null);
  }

  @Transactional
  public void logout(AuthenticatedActor actor) {
    identity.revokeSession(actor.sessionId(), actor.userId());
    identity.audit(actor.userId(), "LOGOUT", "SUCCESS", actor.sessionId().toString(), null, null);
  }

  private AuthDtos.AuthResponse issue(
      IdentityStore.Account account, UUID sessionId, UUID familyId) {
    var access = jwt.issue(new AuthenticatedActor(
        account.id(), sessionId, account.email(), account.role(), account.status()));
    String refreshToken = secrets.generate();
    tokens.insertRefresh(
        account.id(), sessionId, familyId, secrets.hash(refreshToken),
        Instant.now().plus(Duration.ofDays(refreshTtlDays)));
    return new AuthDtos.AuthResponse(
        access.token(), refreshToken, "Bearer", access.expiresAt(), account.id(),
        account.role().name(), account.status().name());
  }

  private BusinessException invalidCredentials() {
    return BusinessException.unauthorized("INVALID_CREDENTIALS", "Email or password is incorrect");
  }

  public record VerificationRequested(UUID userId, String email, String rawToken) {}
  public record PasswordResetRequested(UUID userId, String email, String rawToken) {}
}

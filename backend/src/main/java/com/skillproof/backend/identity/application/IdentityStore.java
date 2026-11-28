package com.skillproof.backend.identity.application;

import com.skillproof.backend.identity.domain.AccountStatus;
import com.skillproof.backend.identity.domain.UserRole;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface IdentityStore {
  record Account(UUID id, String email, String passwordHash, String displayName,
      UserRole role, AccountStatus status, int failedLoginCount, Instant lockedUntil) {}

  Optional<Account> byEmail(String email);
  Optional<Account> byId(UUID id);
  UUID create(String email, String passwordHash, String displayName);
  UUID createSession(UUID userId, String userAgent, String ip, Instant expiresAt);
  void unlockIfExpired(UUID userId);
  void updateLoginSuccess(UUID userId);
  void updateLoginFailure(UUID userId, int count, Instant lockedUntil);
  boolean activeSession(UUID sessionId, UUID userId);
  void revokeSession(UUID sessionId, UUID userId);
  void touchSession(UUID sessionId);
  void updatePassword(UUID userId, String passwordHash);
  void revokeAllSessions(UUID userId);
  boolean isVerified(UUID userId);
  void verifyEmail(UUID userId);
  void audit(UUID userId, String type, String outcome, String subject, String ip, String userAgent);
}

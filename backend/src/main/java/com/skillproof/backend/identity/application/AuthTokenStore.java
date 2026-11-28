package com.skillproof.backend.identity.application;

import com.skillproof.backend.identity.domain.TokenType;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface AuthTokenStore {
  record RefreshToken(UUID id, UUID userId, UUID sessionId, UUID familyId, Instant expiresAt) {}
  UUID insertOneTime(UUID userId, TokenType type, String tokenHash, Instant expiresAt);
  Optional<UUID> consumeOneTime(TokenType type, String tokenHash);
  UUID insertRefresh(UUID userId, UUID sessionId, UUID familyId, String tokenHash, Instant expiresAt);
  Optional<RefreshToken> findKnown(String tokenHash);
  Optional<RefreshToken> findActive(String tokenHash);
  void revokeFamily(UUID familyId);
  boolean consumeAndReplace(UUID oldTokenId, UUID newTokenId);
}

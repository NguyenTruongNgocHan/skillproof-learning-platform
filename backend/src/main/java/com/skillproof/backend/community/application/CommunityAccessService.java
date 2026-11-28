package com.skillproof.backend.community.application;

import com.skillproof.backend.common.application.RequestValues;
import com.skillproof.backend.common.domain.BusinessException;
import com.skillproof.backend.community.infrastructure.CommunityJdbcRepository;
import com.skillproof.backend.identity.domain.AuthenticatedActor;
import com.skillproof.backend.identity.domain.UserRole;
import com.skillproof.backend.identity.application.LearningAccountPolicy;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Invitations and visibility-based access for community content. */
@Service
public class CommunityAccessService {
  private static final SecureRandom RANDOM = new SecureRandom();
  private final CommunityJdbcRepository repository;
  private final CommunityAccessPolicy access;

  public CommunityAccessService(CommunityJdbcRepository repository, CommunityAccessPolicy access) {
    this.repository = repository;
    this.access = access;
  }

  @Transactional
  public Map<String, Object> invite(AuthenticatedActor actor, UUID contentId, Map<String, Object> body) {
    access.requireAuthor(actor, contentId);
    Map<String, Object> content = repository.context(contentId);
    if (!"INVITE_ONLY".equals(content.get("visibility"))) {
      throw BusinessException.conflict("CONTENT_NOT_INVITE_ONLY", "Invitations are available only for invite-only content");
    }
    String email = normalizeEmail(RequestValues.requiredText(body, "email", 320));
    if (!"PUBLISHED".equals(content.get("status"))) {
      throw BusinessException.conflict("CONTENT_NOT_PUBLISHED", "Invitees can only be invited to published content");
    }
    byte[] random = new byte[32];
    RANDOM.nextBytes(random);
    String token = Base64.getUrlEncoder().withoutPadding().encodeToString(random);
    Instant expiresAt = Instant.now().plusSeconds(7L * 24 * 3600);
    UUID invitationId = repository.invite(contentId, actor.userId(), email, sha256(token), expiresAt);
    return Map.of("invitationId", invitationId, "token", token, "expiresAt", expiresAt.toString());
  }

  @Transactional
  public void acceptInvitation(AuthenticatedActor actor, String token) {
    Map<String, Object> invitation = repository.invitation(sha256(token));
    if (!"PENDING".equals(invitation.get("status"))
        || !Instant.now().isBefore(asInstant(invitation.get("expires_at")))) {
      throw BusinessException.conflict("INVITATION_EXPIRED", "Invitation is no longer valid");
    }
    if (!"PUBLISHED".equals(invitation.get("content_status"))
        || !"INVITE_ONLY".equals(invitation.get("visibility"))) {
      throw BusinessException.conflict("INVITATION_TARGET_UNAVAILABLE", "Invitation target is unavailable");
    }
    if (!actor.email().equalsIgnoreCase(String.valueOf(invitation.get("invitee_email")))) {
      throw BusinessException.forbidden("INVITATION_EMAIL_MISMATCH", "Sign in with the invited email address");
    }
    if (repository.acceptInvitation((UUID) invitation.get("id"), actor.userId()) != 1) {
      throw BusinessException.conflict("INVITATION_ALREADY_USED", "Invitation is no longer pending");
    }
  }

  @Transactional
  public UUID requestAccess(AuthenticatedActor actor, UUID contentId) {
    LearningAccountPolicy.requireLearningCapability(actor);
    Map<String, Object> content = repository.context(contentId);
    if (!"INVITE_ONLY".equals(content.get("visibility"))) {
      throw BusinessException.conflict("ACCESS_REQUEST_NOT_AVAILABLE", "Access requests are only available for invite-only content");
    }
    if (!"PUBLISHED".equals(content.get("status"))) {
      throw BusinessException.notFound("COMMUNITY_CONTENT_NOT_FOUND", "Published content not found");
    }
    return repository.requestAccess(contentId, actor.userId());
  }

  public List<Map<String, Object>> accessRequests(AuthenticatedActor actor, UUID contentId) {
    access.requireAuthor(actor, contentId);
    return repository.accessRequests(contentId);
  }

  @Transactional
  public void decideAccessRequest(AuthenticatedActor actor, UUID requestId, Map<String, Object> body) {
    Map<String, Object> request = repository.accessRequest(requestId);
    access.requireAuthor(actor, (UUID) request.get("content_id"));
    if (repository.decideAccessRequest(requestId, actor.userId(), RequestValues.bool(body, "approved", false),
        RequestValues.optionalText(body, "reason", 10000)) != 1) {
      throw BusinessException.conflict("ACCESS_REQUEST_NOT_PENDING", "Access request was already decided");
    }
  }

  public List<Map<String, Object>> media(AuthenticatedActor actor, UUID contentId) {
    access.requireCanInteract(actor, contentId);
    return repository.media(contentId);
  }

  private String normalizeEmail(String value) {
    String email = value.trim().toLowerCase(Locale.ROOT);
    int at = email.indexOf('@');
    if (at < 1 || at != email.lastIndexOf('@') || at == email.length() - 1
        || email.substring(at + 1).indexOf('.') < 1) {
      throw BusinessException.badRequest("INVALID_EMAIL", "Invitation email is invalid");
    }
    return email;
  }

  private String sha256(String raw) {
    try {
      return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
          .digest(raw.getBytes(StandardCharsets.UTF_8)));
    } catch (Exception ex) {
      throw new IllegalStateException(ex);
    }
  }

  private Instant asInstant(Object value) {
    if (value instanceof java.sql.Timestamp timestamp) return timestamp.toInstant();
    if (value instanceof java.time.OffsetDateTime offsetDateTime) return offsetDateTime.toInstant();
    if (value instanceof Instant instant) return instant;
    throw BusinessException.conflict("INVITATION_EXPIRY_INVALID", "Invitation expiry is invalid");
  }
}


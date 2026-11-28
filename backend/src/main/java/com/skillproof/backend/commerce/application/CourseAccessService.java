package com.skillproof.backend.commerce.application;

import com.skillproof.backend.common.application.RequestValues;
import com.skillproof.backend.common.domain.BusinessException;
import com.skillproof.backend.commerce.infrastructure.CommerceJdbcRepository;
import com.skillproof.backend.identity.domain.AuthenticatedActor;
import com.skillproof.backend.identity.domain.UserRole;
import com.skillproof.backend.identity.application.LearningAccountPolicy;
import com.skillproof.backend.organization.application.PermissionService;
import com.skillproof.backend.organization.domain.CoursePermission;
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

/** Course sale policy, restricted-access requests, and course invitation use cases. */
@Service
public class CourseAccessService {
  private static final SecureRandom RANDOM = new SecureRandom();
  private final CommerceJdbcRepository repository;
  private final PermissionService permissions;
  public CourseAccessService(CommerceJdbcRepository repository, PermissionService permissions) {
    this.repository = repository; this.permissions = permissions;
  }

  @Transactional
  public void setSalePolicy(AuthenticatedActor actor, UUID versionId, Map<String, Object> body) {
    permissions.requireCoursePermission(actor, repository.courseForVersion(versionId), CoursePermission.MANAGE_PRICING);
    String mode = RequestValues.requiredText(body, "accessMode", 16);
    if (!List.of("PUBLIC", "RESTRICTED", "INVITE_ONLY").contains(mode)) throw BusinessException.badRequest("INVALID_ACCESS_MODE", "Unsupported access mode");
    repository.createPolicy(versionId, mode, RequestValues.longValue(body, "learningPriceMinor", 0, 0, Long.MAX_VALUE),
        RequestValues.longValue(body, "certificatePriceMinor", 0, 0, Long.MAX_VALUE), instant(body, "enrollmentOpenAt"), instant(body, "enrollmentCloseAt"));
  }

  @Transactional(readOnly = true)
  public Map<String,Object> salePolicy(AuthenticatedActor actor, UUID versionId) {
    permissions.requireCoursePermission(actor, repository.courseForVersion(versionId), CoursePermission.MANAGE_PRICING);
    Map<String,Object> row = repository.enrollmentOffer(versionId);
    Map<String,Object> result = new java.util.LinkedHashMap<>();
    result.put("courseVersionId", versionId);
    result.put("accessMode", row.get("access_mode"));
    result.put("learningPriceMinor", row.get("learning_price_minor"));
    result.put("certificatePriceMinor", row.get("certificate_price_minor"));
    result.put("enrollmentOpenAt", row.get("enrollment_open_at"));
    result.put("enrollmentCloseAt", row.get("enrollment_close_at"));
    result.put("active", row.get("sale_active"));
    return result;
  }

  @Transactional
  public UUID requestAccess(AuthenticatedActor actor, UUID versionId) {
    requireLearner(actor);
    Map<String, Object> offer = repository.enrollmentOffer(versionId);
    if (!"PUBLISHED".equals(offer.get("version_status")) || !"RESTRICTED".equals(offer.get("access_mode"))) throw BusinessException.conflict("ACCESS_REQUEST_NOT_AVAILABLE", "Access requests are available only for published restricted courses");
    return repository.requestCourseAccess(actor.userId(), versionId);
  }

  public List<Map<String, Object>> accessQueue(AuthenticatedActor actor, UUID versionId) {
    permissions.requireCoursePermission(actor, repository.courseForVersion(versionId), CoursePermission.EDIT);
    return repository.pendingAccessRequests(versionId);
  }

  @Transactional
  public void decideAccess(AuthenticatedActor actor, UUID requestId, Map<String, Object> body) {
    Map<String, Object> request = repository.accessRequest(requestId);
    permissions.requireCoursePermission(actor, (UUID) request.get("course_id"), CoursePermission.EDIT);
    if (repository.decideAccessRequest(requestId, actor.userId(), RequestValues.bool(body, "approved", false), RequestValues.optionalText(body, "reason", 10000)) != 1) throw BusinessException.conflict("ACCESS_REQUEST_NOT_PENDING", "Access request is no longer pending");
  }

  @Transactional
  public Map<String, Object> invite(AuthenticatedActor actor, UUID versionId, Map<String, Object> body) {
    permissions.requireCoursePermission(actor, repository.courseForVersion(versionId), CoursePermission.EDIT);
    Map<String, Object> offer = repository.enrollmentOffer(versionId);
    if (!"PUBLISHED".equals(offer.get("version_status")) || !"INVITE_ONLY".equals(offer.get("access_mode"))) throw BusinessException.conflict("COURSE_NOT_INVITE_ONLY", "Invitations are available only for published invite-only courses");
    String email = RequestValues.requiredText(body, "email", 320).trim().toLowerCase(Locale.ROOT);
    int at = email.indexOf('@');
    if (at < 1 || at != email.lastIndexOf('@') || at == email.length() - 1 || email.substring(at + 1).indexOf('.') < 1) throw BusinessException.badRequest("INVALID_EMAIL", "Invitation email is invalid");
    byte[] bytes = new byte[32]; RANDOM.nextBytes(bytes);
    String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    Instant expires = Instant.now().plusSeconds(7L * 24 * 3600);
    UUID invitation = repository.inviteCourse(actor.userId(), email, versionId, sha256(token), expires);
    return Map.of("invitationId", invitation, "token", token, "expiresAt", expires.toString());
  }

  @Transactional
  public void acceptInvitation(AuthenticatedActor actor, String token) {
    requireLearner(actor);
    Map<String, Object> invitation = repository.courseInvitation(sha256(token));
    if (!"PENDING".equals(invitation.get("status")) || !Instant.now().isBefore(asInstant(invitation.get("expires_at")))) throw BusinessException.conflict("INVITATION_EXPIRED", "Invitation is no longer valid");
    if (!"PUBLISHED".equals(invitation.get("version_status"))) throw BusinessException.conflict("INVITATION_TARGET_UNAVAILABLE", "Course version is no longer published");
    if (!actor.email().equalsIgnoreCase(String.valueOf(invitation.get("invitee_email")))) throw BusinessException.forbidden("INVITATION_EMAIL_MISMATCH", "Sign in with the invited email address");
    if (repository.acceptCourseInvitation((UUID) invitation.get("id"), actor.userId()) != 1) throw BusinessException.conflict("INVITATION_ALREADY_USED", "Invitation is no longer pending");
  }

  private void requireLearner(AuthenticatedActor actor) { LearningAccountPolicy.requireLearningCapability(actor); }
  private String sha256(String value) {
    try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8))); }
    catch (Exception ex) { throw new IllegalStateException(ex); }
  }
  private Instant instant(Map<String, Object> body, String key) {
    Object value = body.get(key); if (value == null) return null;
    try { return Instant.parse(String.valueOf(value)); }
    catch (Exception ex) { throw BusinessException.badRequest("INVALID_" + key.toUpperCase(Locale.ROOT), key + " must be ISO-8601 UTC"); }
  }
  private Instant asInstant(Object value) {
    if (value instanceof Instant instant) return instant;
    if (value instanceof java.sql.Timestamp timestamp) return timestamp.toInstant();
    if (value instanceof java.time.OffsetDateTime dateTime) return dateTime.toInstant();
    throw BusinessException.badRequest("INVALID_INVITATION_EXPIRY", "Invitation expiry is invalid");
  }
}

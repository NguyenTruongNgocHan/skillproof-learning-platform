package com.skillproof.backend.organization.application;

import com.skillproof.backend.common.application.RequestValues;
import com.skillproof.backend.common.domain.BusinessException;
import com.skillproof.backend.identity.domain.AuthenticatedActor;
import com.skillproof.backend.organization.domain.CoursePermission;
import com.skillproof.backend.organization.domain.OrganizationAuthority;
import com.skillproof.backend.organization.infrastructure.OrganizationJdbcRepository;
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
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Membership, invitation, organization authority and course-scope permission use cases. */
@Service
public class OrganizationMembershipService {
  private static final SecureRandom RANDOM = new SecureRandom();
  private final OrganizationJdbcRepository repository;
  private final PermissionService permissions;
  private final ApplicationEventPublisher events;

  public OrganizationMembershipService(OrganizationJdbcRepository repository, PermissionService permissions,
      ApplicationEventPublisher events) {
    this.repository = repository;
    this.permissions = permissions;
    this.events = events;
  }

  public List<Map<String, Object>> members(AuthenticatedActor actor, UUID organizationId) {
    permissions.requireOrganizationAuthority(actor, organizationId, OrganizationAuthority.MANAGE_MEMBERS);
    return repository.members(organizationId);
  }

  @Transactional
  public Map<String, Object> invite(AuthenticatedActor actor, UUID organizationId,
      Map<String, Object> body) {
    permissions.requireOrganizationAuthority(actor, organizationId, OrganizationAuthority.MANAGE_MEMBERS);
    if (!"APPROVED".equals(repository.organization(organizationId).get("status"))) {
      throw BusinessException.conflict("ORGANIZATION_NOT_APPROVED", "Only approved organizations may invite members");
    }
    String email = normalizeEmail(RequestValues.requiredText(body, "email", 320));
    byte[] random = new byte[32];
    RANDOM.nextBytes(random);
    String token = Base64.getUrlEncoder().withoutPadding().encodeToString(random);
    Instant expiresAt = Instant.now().plusSeconds(7L * 24 * 3600);
    repository.revokePendingInvitations(organizationId, email);
    UUID invitationId = repository.invitation(organizationId, actor.userId(), email, sha256(token), expiresAt);
    events.publishEvent(new OrganizationInvitationRequested(invitationId, email, token));
    return Map.of("id", invitationId, "organizationId", organizationId, "email", email,
        "status", "PENDING", "createdAt", Instant.now().toString(), "expiresAt", expiresAt.toString());
  }

  public List<Map<String,Object>> invitations(AuthenticatedActor actor, UUID organizationId) {
    permissions.requireOrganizationAuthority(actor, organizationId, OrganizationAuthority.MANAGE_MEMBERS);
    return repository.invitations(organizationId);
  }

  public Map<String,Object> previewInvitation(String token) {
    Map<String,Object> row;
    try { row = repository.invitationPreview(sha256(token)); }
    catch (org.springframework.dao.EmptyResultDataAccessException ex) {
      throw BusinessException.notFound("INVITATION_NOT_FOUND", "Invitation link is invalid or no longer available");
    }
    String status = String.valueOf(row.get("status"));
    if ("PENDING".equals(status) && !Instant.now().isBefore(asInstant(row.get("expires_at")))) status = "EXPIRED";
    Map<String,Object> result = new java.util.LinkedHashMap<>();
    result.put("organizationId", row.get("organization_id"));
    result.put("organizationName", row.get("organization_name"));
    result.put("organizationStatus", row.get("organization_status"));
    result.put("status", status);
    result.put("expiresAt", row.get("expires_at"));
    return result;
  }

  @Transactional
  public void revokeInvitation(AuthenticatedActor actor, UUID organizationId, UUID invitationId) {
    permissions.requireOrganizationAuthority(actor, organizationId, OrganizationAuthority.MANAGE_MEMBERS);
    if (repository.revokeInvitation(organizationId, invitationId) != 1)
      throw BusinessException.conflict("INVITATION_NOT_PENDING", "Only an unexpired pending invitation can be revoked");
  }

  @Transactional
  public void resendInvitation(AuthenticatedActor actor, UUID organizationId, UUID invitationId) {
    permissions.requireOrganizationAuthority(actor, organizationId, OrganizationAuthority.MANAGE_MEMBERS);
    Map<String,Object> row = repository.invitationForResend(organizationId, invitationId);
    if (!List.of("PENDING", "REVOKED", "EXPIRED").contains(String.valueOf(row.get("status")))) throw BusinessException.conflict("INVITATION_NOT_RESENDABLE", "Accepted invitations cannot be resent");
    byte[] random = new byte[32]; RANDOM.nextBytes(random);
    String token = Base64.getUrlEncoder().withoutPadding().encodeToString(random);
    if (repository.rotateInvitation(organizationId, invitationId, sha256(token), Instant.now().plusSeconds(7L * 24 * 3600)) != 1)
      throw BusinessException.conflict("INVITATION_NOT_RESENDABLE", "Invitation cannot be resent");
    events.publishEvent(new OrganizationInvitationRequested(invitationId, String.valueOf(row.get("invitee_email")), token));
  }

  @Transactional
  public void removeMember(AuthenticatedActor actor, UUID organizationId, UUID membershipId) {
    permissions.requireOrganizationAuthority(actor, organizationId, OrganizationAuthority.MANAGE_MEMBERS);
    if (repository.leaveMembership(organizationId, membershipId) != 1)
      throw BusinessException.conflict("MEMBERSHIP_NOT_REMOVABLE", "Membership is already inactive or belongs to the organization owner");
  }

  @Transactional
  public void acceptInvitation(AuthenticatedActor actor, String token) {
    Map<String, Object> invitation = repository.invitation(sha256(token));
    if (!"PENDING".equals(invitation.get("status"))
        || !Instant.now().isBefore(asInstant(invitation.get("expires_at")))) {
      throw BusinessException.conflict("INVITATION_EXPIRED", "Organization invitation is no longer valid");
    }
    if (!"APPROVED".equals(invitation.get("organization_status"))) {
      throw BusinessException.conflict("ORGANIZATION_NOT_APPROVED", "Organization is not accepting members");
    }
    if (!actor.email().equalsIgnoreCase(String.valueOf(invitation.get("invitee_email")))) {
      throw BusinessException.forbidden("INVITATION_EMAIL_MISMATCH", "Sign in with the invited email address");
    }
    UUID invitationId = (UUID) invitation.get("id");
    UUID organizationId = (UUID) invitation.get("organization_id");
    if (repository.acceptInvitation(invitationId, actor.userId(), organizationId) != 1) {
      throw BusinessException.conflict("INVITATION_ALREADY_USED", "Organization invitation is no longer pending");
    }
  }

  @Transactional
  public void grantAuthority(AuthenticatedActor actor, UUID organizationId, UUID membershipId,
      Map<String, Object> body) {
    requireMembershipManager(actor, organizationId);
    OrganizationAuthority authority = parseAuthority(RequestValues.requiredText(body, "authority", 40));
    requireActiveMembership(organizationId, membershipId);
    if (repository.grantAuthority(membershipId, authority.name(), actor.userId()) != 1) {
      throw BusinessException.conflict("MEMBERSHIP_NOT_ACTIVE", "Grant target is not an active member of this organization");
    }
  }

  @Transactional
  public void revokeAuthority(AuthenticatedActor actor, UUID organizationId, UUID membershipId,
      String authorityValue) {
    requireMembershipManager(actor, organizationId);
    OrganizationAuthority authority = parseAuthority(authorityValue);
    requireActiveMembership(organizationId, membershipId);
    if (repository.revokeAuthority(membershipId, authority.name()) == 0) {
      throw BusinessException.notFound("AUTHORITY_GRANT_NOT_FOUND", "Active authority grant was not found");
    }
  }

  public List<Map<String, Object>> authorities(AuthenticatedActor actor, UUID organizationId,
      UUID membershipId) {
    requireMembershipManager(actor, organizationId);
    requireActiveMembership(organizationId, membershipId);
    return repository.authorities(membershipId);
  }

  @Transactional
  public void grantCoursePermission(AuthenticatedActor actor, UUID organizationId, UUID membershipId,
      UUID courseId, Map<String, Object> body) {
    requireMembershipManager(actor, organizationId);
    CoursePermission permission = parseCoursePermission(RequestValues.requiredText(body, "permission", 24));
    requireCourseOrganization(organizationId, courseId);
    requireActiveMembership(organizationId, membershipId);
    repository.grantCourse(organizationId, membershipId, courseId, permission.name(), actor.userId());
  }

  @Transactional
  public void revokeCoursePermission(AuthenticatedActor actor, UUID organizationId, UUID membershipId,
      UUID courseId, String permissionValue) {
    requireMembershipManager(actor, organizationId);
    CoursePermission permission = parseCoursePermission(permissionValue);
    requireCourseOrganization(organizationId, courseId);
    requireActiveMembership(organizationId, membershipId);
    if (repository.revokeCourse(membershipId, courseId, permission.name()) == 0) {
      throw BusinessException.notFound("COURSE_PERMISSION_NOT_FOUND", "Active course permission was not found");
    }
  }

  private void requireMembershipManager(AuthenticatedActor actor, UUID organizationId) {
    permissions.requireOrganizationAuthority(actor, organizationId, OrganizationAuthority.MANAGE_MEMBERS);
  }

  private void requireActiveMembership(UUID organizationId, UUID membershipId) {
    UUID memberUserId = repository.memberUser(membershipId);
    if (!membershipId.equals(repository.membership(organizationId, memberUserId))) {
      throw BusinessException.notFound("MEMBERSHIP_NOT_FOUND", "An active membership in this organization is required");
    }
  }

  private void requireCourseOrganization(UUID organizationId, UUID courseId) {
    if (!organizationId.equals(repository.courseOrganization(courseId))) {
      throw BusinessException.badRequest("COURSE_ORGANIZATION_MISMATCH", "Course does not belong to this organization");
    }
  }

  private OrganizationAuthority parseAuthority(String value) {
    try { return OrganizationAuthority.valueOf(value); }
    catch (IllegalArgumentException ex) {
      throw BusinessException.badRequest("INVALID_AUTHORITY", "Unknown organization authority");
    }
  }

  private CoursePermission parseCoursePermission(String value) {
    try { return CoursePermission.valueOf(value); }
    catch (IllegalArgumentException ex) {
      throw BusinessException.badRequest("INVALID_COURSE_PERMISSION", "Unknown course permission");
    }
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

  private String sha256(String value) {
    try {
      return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
          .digest(value.getBytes(StandardCharsets.UTF_8)));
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

  public record OrganizationInvitationRequested(UUID invitationId, String email, String token) {}
}

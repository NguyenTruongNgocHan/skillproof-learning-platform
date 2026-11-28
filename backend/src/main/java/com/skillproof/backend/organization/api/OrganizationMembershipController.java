package com.skillproof.backend.organization.api;

import com.skillproof.backend.common.application.RequestValues;
import com.skillproof.backend.identity.domain.AuthenticatedActor;
import com.skillproof.backend.organization.application.OrganizationMembershipService;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Organization membership, invitation and scoped authority endpoints. */
@RestController
@RequestMapping("/api/v1")
public class OrganizationMembershipController {
  private final OrganizationMembershipService memberships;

  public OrganizationMembershipController(OrganizationMembershipService memberships) {
    this.memberships = memberships;
  }

  @GetMapping("/organizations/{organizationId}/members")
  public List<Map<String, Object>> members(@AuthenticationPrincipal AuthenticatedActor actor,
      @PathVariable UUID organizationId) {
    return memberships.members(actor, organizationId);
  }

  @PostMapping("/organizations/{organizationId}/invitations")
  @ResponseStatus(HttpStatus.CREATED)
  public Map<String, Object> invite(@AuthenticationPrincipal AuthenticatedActor actor,
      @PathVariable UUID organizationId, @RequestBody Map<String, Object> body) {
    return memberships.invite(actor, organizationId, body);
  }

  @PostMapping("/organization-invitations/accept")
  public Map<String, Object> accept(@AuthenticationPrincipal AuthenticatedActor actor,
      @RequestBody Map<String, Object> body) {
    memberships.acceptInvitation(actor, RequestValues.requiredText(body, "token", 128));
    return Map.of("accepted", true);
  }

  @GetMapping("/organization-invitations/{token}")
  public Map<String,Object> preview(@PathVariable String token) {
    return memberships.previewInvitation(token);
  }

  @GetMapping("/organizations/{organizationId}/invitations")
  public List<Map<String,Object>> invitations(@AuthenticationPrincipal AuthenticatedActor actor,
      @PathVariable UUID organizationId) {
    return memberships.invitations(actor, organizationId);
  }

  @PostMapping("/organizations/{organizationId}/members/{membershipId}/remove")
  public Map<String,Object> removeMember(@AuthenticationPrincipal AuthenticatedActor actor,
      @PathVariable UUID organizationId, @PathVariable UUID membershipId) {
    memberships.removeMember(actor, organizationId, membershipId);
    return Map.of("removed", true);
  }

  @PostMapping("/organizations/{organizationId}/invitations/{invitationId}/revoke")
  public Map<String,Object> revokeInvitation(@AuthenticationPrincipal AuthenticatedActor actor,
      @PathVariable UUID organizationId, @PathVariable UUID invitationId) {
    memberships.revokeInvitation(actor, organizationId, invitationId);
    return Map.of("revoked", true);
  }

  @PostMapping("/organizations/{organizationId}/invitations/{invitationId}/resend")
  public Map<String,Object> resendInvitation(@AuthenticationPrincipal AuthenticatedActor actor,
      @PathVariable UUID organizationId, @PathVariable UUID invitationId) {
    memberships.resendInvitation(actor, organizationId, invitationId);
    return Map.of("sent", true);
  }

  @GetMapping("/organizations/{organizationId}/members/{membershipId}/authorities")
  public List<Map<String, Object>> authorities(@AuthenticationPrincipal AuthenticatedActor actor,
      @PathVariable UUID organizationId, @PathVariable UUID membershipId) {
    return memberships.authorities(actor, organizationId, membershipId);
  }

  @PutMapping("/organizations/{organizationId}/members/{membershipId}/authorities")
  public Map<String, Object> grantAuthority(@AuthenticationPrincipal AuthenticatedActor actor,
      @PathVariable UUID organizationId, @PathVariable UUID membershipId,
      @RequestBody Map<String, Object> body) {
    memberships.grantAuthority(actor, organizationId, membershipId, body);
    return Map.of("granted", true);
  }

  @PostMapping("/organizations/{organizationId}/members/{membershipId}/authorities/{authority}/revoke")
  public Map<String, Object> revokeAuthority(@AuthenticationPrincipal AuthenticatedActor actor,
      @PathVariable UUID organizationId, @PathVariable UUID membershipId,
      @PathVariable String authority) {
    memberships.revokeAuthority(actor, organizationId, membershipId, authority);
    return Map.of("revoked", true);
  }

  @PutMapping("/organizations/{organizationId}/members/{membershipId}/courses/{courseId}/permissions")
  public Map<String, Object> grantCoursePermission(@AuthenticationPrincipal AuthenticatedActor actor,
      @PathVariable UUID organizationId, @PathVariable UUID membershipId, @PathVariable UUID courseId,
      @RequestBody Map<String, Object> body) {
    memberships.grantCoursePermission(actor, organizationId, membershipId, courseId, body);
    return Map.of("granted", true);
  }

  @PostMapping("/organizations/{organizationId}/members/{membershipId}/courses/{courseId}/permissions/{permission}/revoke")
  public Map<String, Object> revokeCoursePermission(@AuthenticationPrincipal AuthenticatedActor actor,
      @PathVariable UUID organizationId, @PathVariable UUID membershipId, @PathVariable UUID courseId,
      @PathVariable String permission) {
    memberships.revokeCoursePermission(actor, organizationId, membershipId, courseId, permission);
    return Map.of("revoked", true);
  }
}

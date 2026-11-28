package com.skillproof.backend.community.api;

import com.skillproof.backend.common.application.RequestValues;
import com.skillproof.backend.community.application.CommunityAccessService;
import com.skillproof.backend.identity.domain.AuthenticatedActor;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Invitation, access-request and visibility-controlled media endpoints. */
@RestController
@RequestMapping("/api/v1")
public class CommunityAccessController {
  private final CommunityAccessService access;
  public CommunityAccessController(CommunityAccessService access) { this.access = access; }

  @PostMapping("/community/content/{id}/invitations")
  public Map<String, Object> invite(@AuthenticationPrincipal AuthenticatedActor actor,
      @PathVariable UUID id, @RequestBody Map<String, Object> body) {
    return access.invite(actor, id, body);
  }

  @PostMapping("/community/invitations/accept")
  public Map<String, Object> acceptInvitation(@AuthenticationPrincipal AuthenticatedActor actor,
      @RequestBody Map<String, Object> body) {
    access.acceptInvitation(actor, RequestValues.requiredText(body, "token", 128));
    return Map.of("accepted", true);
  }

  @PostMapping("/community/content/{id}/access-requests")
  public Map<String, Object> requestAccess(@AuthenticationPrincipal AuthenticatedActor actor,
      @PathVariable UUID id) {
    return Map.of("requestId", access.requestAccess(actor, id));
  }

  @GetMapping("/community/content/{id}/access-requests")
  public List<Map<String, Object>> requests(@AuthenticationPrincipal AuthenticatedActor actor,
      @PathVariable UUID id) {
    return access.accessRequests(actor, id);
  }

  @PostMapping("/community/access-requests/{requestId}/decision")
  public Map<String, Object> decide(@AuthenticationPrincipal AuthenticatedActor actor,
      @PathVariable UUID requestId, @RequestBody Map<String, Object> body) {
    access.decideAccessRequest(actor, requestId, body);
    return Map.of("decided", true);
  }

  @GetMapping("/community/content/{id}/media")
  public List<Map<String, Object>> media(@AuthenticationPrincipal AuthenticatedActor actor,
      @PathVariable UUID id) {
    return access.media(actor, id);
  }
}


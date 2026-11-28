package com.skillproof.backend.organization.api;

import com.skillproof.backend.identity.domain.AuthenticatedActor;
import com.skillproof.backend.organization.application.OrganizationProfileService;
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

/** Organizer endpoints for organization identity and profile revisions. */
@RestController
@RequestMapping("/api/v1")
public class OrganizationProfileController {
  private final OrganizationProfileService profiles;

  public OrganizationProfileController(OrganizationProfileService profiles) {
    this.profiles = profiles;
  }

  @PostMapping("/organizations")
  @ResponseStatus(HttpStatus.CREATED)
  public Map<String, Object> create(@AuthenticationPrincipal AuthenticatedActor actor,
      @RequestBody Map<String, Object> body) {
    return Map.of("organizationId", profiles.create(actor, body), "status", "DRAFT");
  }

  @GetMapping("/organizations")
  public List<Map<String, Object>> mine(@AuthenticationPrincipal AuthenticatedActor actor) {
    return profiles.mine(actor);
  }

  @GetMapping("/organizations/{organizationId}")
  public Map<String, Object> get(@AuthenticationPrincipal AuthenticatedActor actor,
      @PathVariable UUID organizationId) {
    return profiles.get(actor, organizationId);
  }

  @GetMapping("/organizations/{organizationId}/revisions")
  public List<Map<String,Object>> revisions(@AuthenticationPrincipal AuthenticatedActor actor,
      @PathVariable UUID organizationId) {
    return profiles.revisions(actor, organizationId);
  }

  @PutMapping("/organizations/{organizationId}/revision")
  public Map<String, Object> saveRevision(@AuthenticationPrincipal AuthenticatedActor actor,
      @PathVariable UUID organizationId, @RequestBody Map<String, Object> body) {
    return Map.of("revisionId", profiles.saveRevision(actor, organizationId, body));
  }

  @PostMapping("/organizations/{organizationId}/submit-review")
  public Map<String, Object> submitRevision(@AuthenticationPrincipal AuthenticatedActor actor,
      @PathVariable UUID organizationId) {
    profiles.submitRevision(actor, organizationId);
    return Map.of("status", "PENDING");
  }
}

package com.skillproof.backend.organization.api;

import com.skillproof.backend.identity.domain.AuthenticatedActor;
import com.skillproof.backend.organization.application.OrganizationReviewService;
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

/** Admin endpoints for organization review decisions. */
@RestController
@RequestMapping("/api/v1/admin")
public class OrganizationReviewController {
  private final OrganizationReviewService reviews;

  public OrganizationReviewController(OrganizationReviewService reviews) {
    this.reviews = reviews;
  }

  @GetMapping("/organization-review-queue")
  public List<Map<String, Object>> queue(@AuthenticationPrincipal AuthenticatedActor actor) {
    return reviews.queue(actor);
  }

  @GetMapping("/organizations/{organizationId}/revisions")
  public List<Map<String,Object>> revisions(@AuthenticationPrincipal AuthenticatedActor actor,
      @PathVariable UUID organizationId) {
    return reviews.revisions(actor, organizationId);
  }

  @PostMapping("/organizations/{organizationId}/revisions/{revisionId}/decision")
  public Map<String, Object> decide(@AuthenticationPrincipal AuthenticatedActor actor,
      @PathVariable UUID organizationId, @PathVariable UUID revisionId,
      @RequestBody Map<String, Object> body) {
    reviews.decide(actor, organizationId, revisionId, body);
    return Map.of("decided", true);
  }
}

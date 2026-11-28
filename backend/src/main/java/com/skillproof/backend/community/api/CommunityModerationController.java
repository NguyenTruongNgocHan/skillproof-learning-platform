package com.skillproof.backend.community.api;

import com.skillproof.backend.community.application.CommunityModerationService;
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

/** Admin endpoints for review and report moderation. */
@RestController
@RequestMapping("/api/v1")
public class CommunityModerationController {
  private final CommunityModerationService moderation;
  public CommunityModerationController(CommunityModerationService moderation) { this.moderation = moderation; }

  @GetMapping("/admin/community/review-queue")
  public List<Map<String, Object>> queue(@AuthenticationPrincipal AuthenticatedActor actor) {
    return moderation.reviewQueue(actor);
  }

  @PostMapping("/admin/community/revisions/{id}/decision")
  public Map<String, Object> review(@AuthenticationPrincipal AuthenticatedActor actor,
      @PathVariable UUID id, @RequestBody Map<String, Object> body) {
    moderation.reviewRevision(actor, id, body);
    return Map.of("decided", true);
  }

  @GetMapping("/admin/community/reports")
  public List<Map<String, Object>> reports(@AuthenticationPrincipal AuthenticatedActor actor) {
    return moderation.reports(actor);
  }

  @PostMapping("/admin/community/reports/{id}/moderate")
  public Map<String, Object> moderate(@AuthenticationPrincipal AuthenticatedActor actor,
      @PathVariable UUID id, @RequestBody Map<String, Object> body) {
    moderation.moderateReport(actor, id, body);
    return Map.of("moderated", true);
  }
}


package com.skillproof.backend.community.api;

import com.skillproof.backend.community.application.CommunityService;
import com.skillproof.backend.identity.domain.AuthenticatedActor;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Learner ratings, comments and report submission. */
@RestController
@RequestMapping("/api/v1")
public class CommunityFeedbackController {
  private final CommunityService community;
  public CommunityFeedbackController(CommunityService community) { this.community = community; }

  @PostMapping("/community/content/{id}/reviews")
  @ResponseStatus(HttpStatus.CREATED)
  public Map<String, Object> review(@AuthenticationPrincipal AuthenticatedActor actor,
      @PathVariable UUID id, @RequestBody Map<String, Object> body) {
    return Map.of("reviewId", community.reviewContent(actor, id, body));
  }

  @PostMapping("/community/content/{id}/comments")
  @ResponseStatus(HttpStatus.CREATED)
  public Map<String, Object> comment(@AuthenticationPrincipal AuthenticatedActor actor,
      @PathVariable UUID id, @RequestBody Map<String, Object> body) {
    return Map.of("commentId", community.comment(actor, id, body));
  }

  @PostMapping("/community/reports")
  @ResponseStatus(HttpStatus.CREATED)
  public Map<String, Object> report(@AuthenticationPrincipal AuthenticatedActor actor,
      @RequestBody Map<String, Object> body) {
    return Map.of("reportId", community.report(actor, body));
  }
}


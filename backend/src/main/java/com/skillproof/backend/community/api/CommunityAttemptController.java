package com.skillproof.backend.community.api;

import com.skillproof.backend.community.application.CommunityAttemptService;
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

/** Learner endpoints for community practice attempts. */
@RestController
@RequestMapping("/api/v1")
public class CommunityAttemptController {
  private final CommunityAttemptService attempts;
  public CommunityAttemptController(CommunityAttemptService attempts) { this.attempts = attempts; }

  @PostMapping("/community/content/{id}/attempts")
  @ResponseStatus(HttpStatus.CREATED)
  public Map<String, Object> start(@AuthenticationPrincipal AuthenticatedActor actor,
      @PathVariable UUID id) {
    return Map.of("attemptId", attempts.start(actor, id));
  }

  @PostMapping("/community/attempts/{id}/answers")
  public Map<String, Object> answer(@AuthenticationPrincipal AuthenticatedActor actor,
      @PathVariable UUID id, @RequestBody Map<String, Object> body) {
    attempts.answer(actor, id, body);
    return Map.of("saved", true);
  }

  @PostMapping("/community/attempts/{id}/submit")
  public Map<String, Object> submit(@AuthenticationPrincipal AuthenticatedActor actor,
      @PathVariable UUID id) {
    return Map.of("scorePercent", attempts.submit(actor, id));
  }
}


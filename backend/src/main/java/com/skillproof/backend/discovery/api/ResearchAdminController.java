package com.skillproof.backend.discovery.api;

import com.skillproof.backend.discovery.application.PersonalDataRequestService;
import com.skillproof.backend.discovery.application.ResearchAnalyticsService;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin")
public class ResearchAdminController {
  private final PersonalDataRequestService requests;
  private final ResearchAnalyticsService analytics;
  public ResearchAdminController(PersonalDataRequestService requests, ResearchAnalyticsService analytics) {
    this.requests = requests; this.analytics = analytics;
  }

  @GetMapping("/research-data-requests")
  public List<Map<String, Object>> queue(@AuthenticationPrincipal AuthenticatedActor actor) { return requests.queue(actor); }
  @PostMapping("/research-data-requests/{requestId}/decision")
  public Map<String, Object> decide(@AuthenticationPrincipal AuthenticatedActor actor,
      @PathVariable UUID requestId, @RequestBody Map<String, Object> body) {
    requests.decide(actor, requestId, Boolean.TRUE.equals(body.get("approved")));
    return Map.of("decided", true);
  }
  @GetMapping("/research/aggregates")
  public List<Map<String, Object>> aggregate(@AuthenticationPrincipal AuthenticatedActor actor,
      @RequestParam String purpose) { return analytics.aggregates(actor, purpose); }
}

package com.skillproof.backend.discovery.api;

import com.skillproof.backend.discovery.application.LearnerConnectionService;
import com.skillproof.backend.identity.domain.AuthenticatedActor;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class OrganizationLearnerConnectionController {
  private final LearnerConnectionService connections;
  public OrganizationLearnerConnectionController(LearnerConnectionService connections) { this.connections = connections; }

  @PostMapping("/organizations/{organizationId}/learner-connections")
  @ResponseStatus(HttpStatus.CREATED)
  public Map<String, Object> request(@AuthenticationPrincipal AuthenticatedActor actor,
      @PathVariable UUID organizationId, @RequestBody Map<String, Object> body) {
    UUID learnerId = uuid(body.get("learnerId"));
    String message = body.get("message") == null ? null : String.valueOf(body.get("message"));
    return Map.of("connectionId", connections.request(actor, organizationId, learnerId, message));
  }
  @GetMapping("/me/organization-connections")
  public List<Map<String, Object>> mine(@AuthenticationPrincipal AuthenticatedActor actor) { return connections.mine(actor); }
  @GetMapping("/organizations/{organizationId}/learner-connections")
  public List<Map<String, Object>> organization(@AuthenticationPrincipal AuthenticatedActor actor,
      @PathVariable UUID organizationId) { return connections.organization(actor, organizationId); }
  @PostMapping("/organization-connections/{connectionId}/decision")
  public Map<String, Object> decide(@AuthenticationPrincipal AuthenticatedActor actor,
      @PathVariable UUID connectionId, @RequestBody Map<String, Object> body) {
    connections.decide(actor, connectionId, String.valueOf(body.get("decision")));
    return Map.of("decided", true);
  }
  private UUID uuid(Object value) {
    try { return UUID.fromString(String.valueOf(value)); }
    catch (Exception ex) { throw com.skillproof.backend.common.domain.BusinessException.badRequest("INVALID_LEARNER_ID", "learnerId must be a UUID"); }
  }
}

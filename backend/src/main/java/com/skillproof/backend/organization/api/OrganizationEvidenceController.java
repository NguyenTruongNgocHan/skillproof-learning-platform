package com.skillproof.backend.organization.api;

import com.skillproof.backend.identity.domain.AuthenticatedActor;
import com.skillproof.backend.organization.application.OrganizationEvidenceService;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/organizations/{organizationId}/revisions/{revisionId}/evidence")
public class OrganizationEvidenceController {
  private final OrganizationEvidenceService evidence;

  public OrganizationEvidenceController(OrganizationEvidenceService evidence) { this.evidence = evidence; }

  @GetMapping
  public List<Map<String,Object>> list(@AuthenticationPrincipal AuthenticatedActor actor,
      @PathVariable UUID organizationId, @PathVariable UUID revisionId) {
    return evidence.list(actor, organizationId, revisionId);
  }

  @PostMapping
  @ResponseStatus(HttpStatus.CREATED)
  public Map<String,Object> attach(@AuthenticationPrincipal AuthenticatedActor actor,
      @PathVariable UUID organizationId, @PathVariable UUID revisionId, @RequestBody Map<String,Object> body) {
    return Map.of("evidenceId", evidence.attach(actor, organizationId, revisionId, body));
  }

  @DeleteMapping("/{evidenceId}")
  public Map<String,Object> remove(@AuthenticationPrincipal AuthenticatedActor actor,
      @PathVariable UUID organizationId, @PathVariable UUID revisionId, @PathVariable UUID evidenceId) {
    evidence.remove(actor, organizationId, revisionId, evidenceId);
    return Map.of("deleted", true);
  }
}

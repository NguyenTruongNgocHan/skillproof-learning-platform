package com.skillproof.backend.organization.api;

import com.skillproof.backend.identity.domain.AuthenticatedActor;
import com.skillproof.backend.organization.application.OrganizationGovernanceService;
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

@RestController
@RequestMapping("/api/v1/admin/organizations")
public class OrganizationGovernanceController {
  private final OrganizationGovernanceService governance;

  public OrganizationGovernanceController(OrganizationGovernanceService governance) { this.governance = governance; }

  @GetMapping("/governance")
  public List<Map<String, Object>> list(@AuthenticationPrincipal AuthenticatedActor actor) { return governance.list(actor); }

  @PostMapping("/{organizationId}/suspend")
  public Map<String, Object> suspend(@AuthenticationPrincipal AuthenticatedActor actor,
      @PathVariable UUID organizationId, @RequestBody Map<String, Object> body) {
    governance.changeStatus(actor, organizationId, true, body);
    return Map.of("organizationId", organizationId, "status", "SUSPENDED");
  }

  @PostMapping("/{organizationId}/restore")
  public Map<String, Object> restore(@AuthenticationPrincipal AuthenticatedActor actor,
      @PathVariable UUID organizationId, @RequestBody Map<String, Object> body) {
    governance.changeStatus(actor, organizationId, false, body);
    return Map.of("organizationId", organizationId, "status", "APPROVED");
  }
}

package com.skillproof.backend.operations.api;

import com.skillproof.backend.identity.domain.AuthenticatedActor;
import com.skillproof.backend.operations.application.ReconciliationService;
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

/** Admin APIs for triaging and resolving external reconciliation events. */
@RestController
@RequestMapping("/api/v1/admin/reconciliation-events")
public class ReconciliationController {
  private final ReconciliationService reconciliation;

  public ReconciliationController(ReconciliationService reconciliation) { this.reconciliation=reconciliation; }

  @GetMapping
  public List<Map<String,Object>> search(@AuthenticationPrincipal AuthenticatedActor actor,
      @RequestParam(required=false) String provider,@RequestParam(required=false) String status,
      @RequestParam(defaultValue="50") int limit,@RequestParam(defaultValue="0") int offset) {
    return reconciliation.search(actor,provider,status,limit,offset);
  }

  @PostMapping("/{eventId}/resolve")
  public Map<String,Object> resolve(@AuthenticationPrincipal AuthenticatedActor actor,
      @PathVariable UUID eventId,@RequestBody Map<String,Object> body) {
    reconciliation.resolve(actor,eventId,body.get("resolution") instanceof String text?text:null);
    return Map.of("eventId",eventId,"status","RESOLVED");
  }
}

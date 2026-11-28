package com.skillproof.backend.discovery.api;

import com.skillproof.backend.discovery.application.PersonalDataRequestService;
import com.skillproof.backend.discovery.application.ResearchConsentService;
import com.skillproof.backend.identity.domain.AuthenticatedActor;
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
@RequestMapping("/api/v1/me")
public class LearnerPrivacyController {
  private final ResearchConsentService consents;
  private final PersonalDataRequestService requests;
  public LearnerPrivacyController(ResearchConsentService consents, PersonalDataRequestService requests) {
    this.consents = consents; this.requests = requests;
  }

  @GetMapping("/research-consents")
  public List<Map<String, Object>> consents(@AuthenticationPrincipal AuthenticatedActor actor) { return consents.mine(actor); }
  @PostMapping("/research-consents")
  @ResponseStatus(HttpStatus.CREATED)
  public Map<String, Object> consent(@AuthenticationPrincipal AuthenticatedActor actor, @RequestBody Map<String, Object> body) {
    return Map.of("consentId", consents.record(actor, body));
  }
  @PostMapping("/research-data-requests")
  @ResponseStatus(HttpStatus.CREATED)
  public Map<String, Object> request(@AuthenticationPrincipal AuthenticatedActor actor, @RequestBody Map<String, Object> body) {
    return Map.of("requestId", requests.create(actor, body));
  }
  @GetMapping("/research-data-requests")
  public List<Map<String, Object>> requests(@AuthenticationPrincipal AuthenticatedActor actor) { return requests.mine(actor); }
  @DeleteMapping("/research-data-requests/{requestId}")
  public Map<String, Object> cancel(@AuthenticationPrincipal AuthenticatedActor actor, @PathVariable UUID requestId) {
    requests.cancel(actor, requestId); return Map.of("cancelled", true);
  }
  @PostMapping("/research-data-requests/{requestId}/export")
  public Map<String, Object> export(@AuthenticationPrincipal AuthenticatedActor actor, @PathVariable UUID requestId) {
    return requests.export(actor, requestId);
  }
  @PostMapping("/research-data-requests/{requestId}/execute-deletion")
  public Map<String, Object> anonymize(@AuthenticationPrincipal AuthenticatedActor actor, @PathVariable UUID requestId) {
    requests.anonymize(actor, requestId);
    return Map.of("accountDeactivated", true, "personalProfileRemoved", true,
        "retainedRecords", "Academic, financial and on-chain provenance records remain under a pseudonymous account");
  }
}

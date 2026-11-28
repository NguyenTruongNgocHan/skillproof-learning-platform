package com.skillproof.backend.certification.api;

import com.skillproof.backend.certification.api.model.DecisionRequest;
import com.skillproof.backend.certification.api.model.WalletChallengeRequest;
import com.skillproof.backend.certification.api.model.WalletSignatureRequest;
import com.skillproof.backend.certification.application.IssuerManagementService;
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
public class IssuerApplicationController {
  private final IssuerManagementService issuers;
  public IssuerApplicationController(IssuerManagementService issuers) { this.issuers = issuers; }

  @PostMapping("/organizations/{organizationId}/issuer-applications")
  @ResponseStatus(HttpStatus.CREATED)
  public Map<String, Object> create(@AuthenticationPrincipal AuthenticatedActor actor,
      @PathVariable UUID organizationId) {
    return Map.of("applicationId", issuers.create(actor, organizationId));
  }

  @PostMapping("/issuer-applications/{applicationId}/evidence")
  public Map<String, Object> addEvidence(@AuthenticationPrincipal AuthenticatedActor actor,
      @PathVariable UUID applicationId, @RequestBody Map<String, Object> request) {
    issuers.addEvidence(actor, applicationId, request);
    return Map.of("added", true);
  }

  @PostMapping("/issuer-applications/{applicationId}/submit")
  public Map<String, Object> submit(@AuthenticationPrincipal AuthenticatedActor actor,
      @PathVariable UUID applicationId) {
    issuers.submit(actor, applicationId);
    return Map.of("status", "PENDING");
  }

  @GetMapping("/admin/issuer-applications")
  public List<Map<String, Object>> queue(@AuthenticationPrincipal AuthenticatedActor actor) {
    return issuers.queue(actor);
  }

  @GetMapping("/admin/issuer-applications/{applicationId}/evidence")
  public List<Map<String, Object>> evidence(@AuthenticationPrincipal AuthenticatedActor actor,
      @PathVariable UUID applicationId) {
    return issuers.evidence(actor, applicationId);
  }

  @PostMapping("/admin/issuer-applications/{applicationId}/decision")
  public Map<String, Object> decide(@AuthenticationPrincipal AuthenticatedActor actor,
      @PathVariable UUID applicationId, @RequestBody DecisionRequest request) {
    issuers.decide(actor, applicationId, request.toValues());
    return Map.of("decided", true);
  }

  @PostMapping("/issuer-applications/{applicationId}/wallet-challenge")
  public Map<String, Object> walletChallenge(@AuthenticationPrincipal AuthenticatedActor actor,
      @PathVariable UUID applicationId, @RequestBody WalletChallengeRequest request) {
    return issuers.challenge(actor, applicationId, request.toValues());
  }

  @PostMapping("/issuer-wallets/{walletId}/verify")
  public Map<String, Object> verifyWallet(@AuthenticationPrincipal AuthenticatedActor actor,
      @PathVariable UUID walletId, @RequestBody WalletSignatureRequest request) {
    issuers.verify(actor, walletId, request.toValues());
    return Map.of("verified", true);
  }
}

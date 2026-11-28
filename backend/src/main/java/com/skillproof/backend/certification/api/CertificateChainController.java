package com.skillproof.backend.certification.api;

import com.skillproof.backend.certification.api.model.ChainTransactionRequest;
import com.skillproof.backend.certification.application.CertificateChainService;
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

@RestController
@RequestMapping("/api/v1")
public class CertificateChainController {
  private final CertificateChainService chain;
  public CertificateChainController(CertificateChainService chain) { this.chain = chain; }

  @GetMapping("/admin/certificate-chain-operations")
  public List<Map<String, Object>> queue(@AuthenticationPrincipal AuthenticatedActor actor) {
    return chain.queue(actor);
  }

  @GetMapping("/certificate-chain-operations/{operationId}/signing-payload")
  public Map<String, Object> signingPayload(@AuthenticationPrincipal AuthenticatedActor actor,
      @PathVariable UUID operationId) {
    return chain.signingPayload(actor, operationId);
  }

  @PostMapping("/certificate-chain-operations/{operationId}/submit")
  public Map<String, Object> submit(@AuthenticationPrincipal AuthenticatedActor actor,
      @PathVariable UUID operationId, @RequestBody ChainTransactionRequest request) {
    chain.submit(actor, operationId, request.toValues());
    return Map.of("status", "SUBMITTED");
  }

  @PostMapping("/admin/certificate-chain-operations/{operationId}/confirm")
  public Map<String, Object> confirm(@AuthenticationPrincipal AuthenticatedActor actor,
      @PathVariable UUID operationId) {
    chain.confirm(actor, operationId);
    return Map.of("status", "CONFIRMED");
  }

  @PostMapping("/admin/certificate-chain-operations/{operationId}/retry-reverted")
  public Map<String, Object> retryReverted(@AuthenticationPrincipal AuthenticatedActor actor,
      @PathVariable UUID operationId) {
    chain.retryReverted(actor, operationId);
    return Map.of("status", "RETRYABLE");
  }
}

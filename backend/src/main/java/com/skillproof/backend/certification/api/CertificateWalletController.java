package com.skillproof.backend.certification.api;

import com.skillproof.backend.certification.api.model.WalletChallengeRequest;
import com.skillproof.backend.certification.api.model.WalletSignatureRequest;
import com.skillproof.backend.certification.application.LearnerWalletService;
import com.skillproof.backend.identity.domain.AuthenticatedActor;
import java.util.Map;
import java.util.UUID;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class CertificateWalletController {
  private final LearnerWalletService wallets;
  public CertificateWalletController(LearnerWalletService wallets) { this.wallets = wallets; }

  @PostMapping("/me/certificate-wallet-challenges")
  public Map<String, Object> challenge(@AuthenticationPrincipal AuthenticatedActor actor,
      @RequestBody WalletChallengeRequest request) {
    return wallets.challenge(actor, request.toValues());
  }

  @PostMapping("/me/certificate-wallets/{walletId}/verify")
  public Map<String, Object> verify(@AuthenticationPrincipal AuthenticatedActor actor,
      @PathVariable UUID walletId, @RequestBody WalletSignatureRequest request) {
    wallets.verify(actor, walletId, request.toValues());
    return Map.of("verified", true);
  }
}

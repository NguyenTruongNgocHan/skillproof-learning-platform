package com.skillproof.backend.blockchain.api;

import com.skillproof.backend.blockchain.application.OrganizationWalletService;
import java.util.*;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
public class OrganizationWalletController {
  private final OrganizationWalletService s;

  public OrganizationWalletController(OrganizationWalletService s) {
    this.s = s;
  }

  public record AddressInput(String address) {}

  public record ProofInput(UUID challengeId, String signature) {}

  public record Reason(String reason) {}

  public record TransactionInput(String transactionHash) {}

  @GetMapping("/organizations/{org}/certificate-signing-queue")
  public List<Map<String, Object>> queue(
      Authentication a, @PathVariable UUID org, @RequestParam(defaultValue = "0") int page) {
    return s.signingQueue((UUID) a.getPrincipal(), org, page);
  }

  @GetMapping("/admin/issuer-wallets")
  public List<Map<String, Object>> pending(Authentication a) {
    return s.pending((UUID) a.getPrincipal());
  }

  @GetMapping("/wallet-intents/{id}")
  public Map<String, Object> status(Authentication a, @PathVariable UUID id) {
    return s.status((UUID) a.getPrincipal(), id);
  }

  @PostMapping("/organizations/{org}/issuer-wallet/challenges")
  public Map<String, Object> challenge(
      Authentication a, @PathVariable UUID org, @RequestBody AddressInput p) {
    return s.challenge((UUID) a.getPrincipal(), org, p.address());
  }

  @PostMapping("/organizations/{org}/issuer-wallet/prove")
  public UUID prove(Authentication a, @PathVariable UUID org, @RequestBody ProofInput p) {
    return s.prove((UUID) a.getPrincipal(), org, p.challengeId(), p.signature());
  }

  @GetMapping("/organizations/{org}/issuer-wallet")
  public List<Map<String, Object>> list(Authentication a, @PathVariable UUID org) {
    return s.list((UUID) a.getPrincipal(), org);
  }

  @PostMapping("/admin/issuer-wallets/{id}/authorization-intents")
  public Map<String, Object> authorize(
      Authentication a, @PathVariable UUID id, @RequestBody Reason p) {
    return s.authorize((UUID) a.getPrincipal(), id, p.reason());
  }

  @PostMapping("/admin/issuer-wallets/{id}/reject")
  public void reject(Authentication a, @PathVariable UUID id, @RequestBody Reason p) {
    s.reject((UUID) a.getPrincipal(), id, p.reason());
  }

  @PostMapping("/admin/organizations/{org}/issuer-wallet/suspension")
  public UUID suspend(Authentication a, @PathVariable UUID org, @RequestBody Reason p) {
    return s.suspend((UUID) a.getPrincipal(), org, p.reason());
  }

  @PostMapping("/certificates/{id}/proof-intents/{action}")
  public Map<String, Object> prepare(
      Authentication a, @PathVariable UUID id, @PathVariable String action) {
    return s.prepareProof((UUID) a.getPrincipal(), id, action);
  }

  @PostMapping("/wallet-intents/{id}/transactions")
  public void submitted(Authentication a, @PathVariable UUID id, @RequestBody TransactionInput p) {
    s.submitted((UUID) a.getPrincipal(), id, p.transactionHash());
  }
}

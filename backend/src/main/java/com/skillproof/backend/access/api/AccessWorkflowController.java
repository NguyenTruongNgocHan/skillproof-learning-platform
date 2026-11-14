package com.skillproof.backend.access.api;

import com.skillproof.backend.access.application.AccessWorkflowService;
import com.skillproof.backend.commerce.domain.ProductType;
import java.util.*;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
public class AccessWorkflowController {
  private final AccessWorkflowService s;

  public AccessWorkflowController(AccessWorkflowService s) {
    this.s = s;
  }

  public record Policy(ProductType type, UUID product, String mode) {}

  public record Invite(String email, ProductType type, UUID product) {}

  public record Token(String token) {}

  public record Activate(String token, String name, String password) {}

  public record Apply(ProductType type, UUID product, String note) {}

  public record Decision(boolean approve, String reason) {}

  @GetMapping("/access-policies/{type}/{product}")
  public Map<String, Object> policy(
      Authentication a, @PathVariable ProductType type, @PathVariable UUID product) {
    return s.readPolicy((UUID) a.getPrincipal(), type, product);
  }

  @PutMapping("/access-policies")
  public void policy(Authentication a, @RequestBody Policy r) {
    s.policy((UUID) a.getPrincipal(), r.type(), r.product(), r.mode());
  }

  @PostMapping("/organizations/{org}/learner-invitations")
  public UUID invite(Authentication a, @PathVariable UUID org, @RequestBody Invite r) {
    return s.invite((UUID) a.getPrincipal(), org, r.email(), r.type(), r.product());
  }

  @PostMapping("/learner-invitations/accept")
  public void accept(Authentication a, @RequestBody Token r) {
    s.accept((UUID) a.getPrincipal(), r.token());
  }

  @PostMapping("/auth/activate-access-invitation")
  public UUID activate(@RequestBody Activate r) {
    return s.activate(r.token(), r.name(), r.password());
  }

  @DeleteMapping("/learner-invitations/{id}")
  public void revoke(Authentication a, @PathVariable UUID id) {
    s.revokeInvitation((UUID) a.getPrincipal(), id);
  }

  @PostMapping("/access-applications")
  public UUID apply(Authentication a, @RequestBody Apply r) {
    return s.apply((UUID) a.getPrincipal(), r.type(), r.product(), r.note());
  }

  @PostMapping("/access-applications/{id}/decision")
  public void decide(Authentication a, @PathVariable UUID id, @RequestBody Decision r) {
    s.decide((UUID) a.getPrincipal(), id, r.approve(), r.reason());
  }

  @GetMapping("/organizations/{org}/access-applications")
  public List<Map<String, Object>> requests(Authentication a, @PathVariable UUID org) {
    return s.requests((UUID) a.getPrincipal(), org);
  }
}

package com.skillproof.backend.operations.api;

import com.skillproof.backend.identity.domain.AuthenticatedActor;
import com.skillproof.backend.identity.domain.UserRole;
import com.skillproof.backend.operations.application.AdminAccountService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.util.Map;
import java.util.UUID;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/admin/accounts")
public class AdminAccountController {
  private final AdminAccountService service;
  public AdminAccountController(AdminAccountService service) { this.service = service; }
  public record RoleRequest(@NotNull UserRole role) {}
  public record StatusRequest(@NotBlank String status) {}

  @PatchMapping("/{id}/role")
  public Map<String, String> changeRole(
      @AuthenticationPrincipal AuthenticatedActor actor,
      @PathVariable UUID id, @Valid @RequestBody RoleRequest request) {
    service.changeRole(actor, id, request.role());
    return Map.of("status", "updated");
  }

  @PatchMapping("/{id}/status")
  public Map<String, String> changeStatus(
      @AuthenticationPrincipal AuthenticatedActor actor,
      @PathVariable UUID id, @Valid @RequestBody StatusRequest request) {
    service.changeStatus(actor, id, request.status());
    return Map.of("status", "updated");
  }
}

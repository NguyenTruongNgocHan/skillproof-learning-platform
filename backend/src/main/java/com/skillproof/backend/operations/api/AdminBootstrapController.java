package com.skillproof.backend.operations.api;

import com.skillproof.backend.operations.application.AdminAccountService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import java.util.Map;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/ops/bootstrap")
public class AdminBootstrapController {
  private final AdminAccountService service;
  public AdminBootstrapController(AdminAccountService service) { this.service = service; }
  public record BootstrapRequest(@Email @NotBlank String email) {}

  @PostMapping("/first-admin")
  public Map<String, String> bootstrapFirstAdmin(
      @RequestHeader("X-Bootstrap-Secret") String secret,
      @Valid @RequestBody BootstrapRequest request) {
    service.bootstrapFirstAdmin(request.email(), secret);
    return Map.of("status", "bootstrapped");
  }
}

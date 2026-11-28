package com.skillproof.backend.identity.api;

import com.skillproof.backend.identity.application.CurrentAccountProfileService;
import com.skillproof.backend.identity.domain.AuthenticatedActor;
import java.util.Map;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/me")
public class CurrentAccountController {
  private final CurrentAccountProfileService profiles;

  public CurrentAccountController(CurrentAccountProfileService profiles) { this.profiles = profiles; }

  @GetMapping
  public AuthenticatedActor current(@AuthenticationPrincipal AuthenticatedActor actor) { return actor; }

  @GetMapping("/profile")
  public Map<String, Object> profile(@AuthenticationPrincipal AuthenticatedActor actor) { return profiles.get(actor); }

  @PutMapping("/profile")
  public Map<String, Object> updateProfile(@AuthenticationPrincipal AuthenticatedActor actor,
      @RequestBody Map<String, Object> body) { return profiles.update(actor, body); }
}

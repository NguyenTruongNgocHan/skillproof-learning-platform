package com.skillproof.backend.community.api;

import com.skillproof.backend.community.application.CommunityModerationService;
import java.util.*;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
public class CommunityModerationController {
  private final CommunityModerationService s;

  public CommunityModerationController(CommunityModerationService s) {
    this.s = s;
  }

  public record Report(String reason) {}

  public record Resolution(boolean remove, String reason) {}

  @PostMapping("/community/{id}/reports")
  public UUID report(Authentication a, @PathVariable UUID id, @RequestBody Report r) {
    return s.report((UUID) a.getPrincipal(), id, r.reason());
  }

  @GetMapping("/admin/community-reports")
  public List<Map<String, Object>> reports(Authentication a) {
    return s.reports((UUID) a.getPrincipal());
  }

  @PostMapping("/admin/community-reports/{id}/resolve")
  public void resolve(Authentication a, @PathVariable UUID id, @RequestBody Resolution r) {
    s.resolve((UUID) a.getPrincipal(), id, r.remove(), r.reason());
  }
}

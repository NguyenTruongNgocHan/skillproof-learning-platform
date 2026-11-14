package com.skillproof.backend.organization.api;

import com.skillproof.backend.organization.application.ScopedPermissionService;
import java.util.*;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/organizations/{org}/permissions")
public class ScopedPermissionController {
  private final ScopedPermissionService service;

  public ScopedPermissionController(ScopedPermissionService s) {
    service = s;
  }

  public record Policy(UUID member, String action, String scope, UUID resource, boolean active) {}

  @PutMapping
  public Map<String, Object> set(Authentication a, @PathVariable UUID org, @RequestBody Policy p) {
    return Map.of(
        "id",
        service.grant(
            (UUID) a.getPrincipal(),
            org,
            p.member(),
            p.action(),
            p.scope(),
            p.resource(),
            p.active()));
  }

  @GetMapping
  public List<Map<String, Object>> mine(Authentication a, @PathVariable UUID org) {
    return service.capabilities((UUID) a.getPrincipal(), org);
  }
}

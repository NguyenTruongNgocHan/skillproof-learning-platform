package com.skillproof.backend.realtime.api;

import com.skillproof.backend.realtime.application.BattleGovernanceService;
import java.util.*;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
public class BattleGovernanceController {
  private final BattleGovernanceService s;

  public BattleGovernanceController(BattleGovernanceService s) {
    this.s = s;
  }

  public record Decision(String reason) {}

  @GetMapping("/realtime/history")
  public List<Map<String, Object>> history(
      Authentication a, @RequestParam(defaultValue = "0") int page) {
    return s.history((UUID) a.getPrincipal(), page);
  }

  @GetMapping("/admin/battles")
  public List<Map<String, Object>> list(
      Authentication a, @RequestParam(defaultValue = "0") int page) {
    return s.list((UUID) a.getPrincipal(), page);
  }

  @GetMapping("/admin/battles/{id}/review")
  public Map<String, Object> review(
      Authentication a, @PathVariable UUID id, @RequestParam String reason) {
    return s.review((UUID) a.getPrincipal(), id, reason);
  }

  @PostMapping("/admin/battles/{id}/invalidate")
  public void invalidate(Authentication a, @PathVariable UUID id, @RequestBody Decision d) {
    s.invalidate((UUID) a.getPrincipal(), id, d.reason());
  }
}

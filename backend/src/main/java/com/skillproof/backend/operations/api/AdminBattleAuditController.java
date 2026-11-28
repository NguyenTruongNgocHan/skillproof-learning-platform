package com.skillproof.backend.operations.api;

import com.skillproof.backend.identity.domain.AuthenticatedActor;
import com.skillproof.backend.operations.application.AdminBattleAuditService;
import java.util.List;
import java.util.Map;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Read-only operational trace for administrators investigating battle reports. */
@RestController
@RequestMapping("/api/v1/admin/battles")
public class AdminBattleAuditController {
  private final AdminBattleAuditService battles;

  public AdminBattleAuditController(AdminBattleAuditService battles) {
    this.battles = battles;
  }

  @GetMapping
  public List<Map<String, Object>> recent(
      @AuthenticationPrincipal AuthenticatedActor actor,
      @RequestParam(required = false) String status,
      @RequestParam(defaultValue = "50") int limit,
      @RequestParam(defaultValue = "0") int offset) {
    return battles.recent(actor, status, limit, offset);
  }
}

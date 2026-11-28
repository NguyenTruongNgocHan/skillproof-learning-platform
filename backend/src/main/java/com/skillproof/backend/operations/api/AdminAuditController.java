package com.skillproof.backend.operations.api;

import com.skillproof.backend.identity.domain.AuthenticatedActor;
import com.skillproof.backend.operations.application.AdminAuditService;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Administrative search API for security audit records. */
@RestController
@RequestMapping("/api/v1/admin/security-audit-events")
public class AdminAuditController {
  private final AdminAuditService audit;

  public AdminAuditController(AdminAuditService audit) {
    this.audit = audit;
  }

  @GetMapping
  public List<Map<String,Object>> search(@AuthenticationPrincipal AuthenticatedActor actor,
      @RequestParam(required=false) UUID userId,@RequestParam(required=false) String eventType,
      @RequestParam(required=false) String outcome,@RequestParam(required=false) String subject,
      @RequestParam(required=false) @DateTimeFormat(iso=DateTimeFormat.ISO.DATE_TIME) Instant from,
      @RequestParam(required=false) @DateTimeFormat(iso=DateTimeFormat.ISO.DATE_TIME) Instant to,
      @RequestParam(defaultValue="50") int limit,@RequestParam(defaultValue="0") int offset) {
    return audit.search(actor,userId,eventType,outcome,subject,from,to,limit,offset);
  }
}

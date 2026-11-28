package com.skillproof.backend.commerce.api;

import com.skillproof.backend.commerce.application.VoucherService;
import com.skillproof.backend.identity.domain.AuthenticatedActor;
import java.util.Map;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/vouchers")
public class VoucherAdminController {
  private final VoucherService vouchers;
  public VoucherAdminController(VoucherService vouchers) { this.vouchers = vouchers; }

  @GetMapping
  public List<Map<String,Object>> list(@AuthenticationPrincipal AuthenticatedActor actor) { return vouchers.list(actor); }

  @PostMapping
  @ResponseStatus(HttpStatus.CREATED)
  public Map<String, Object> create(@AuthenticationPrincipal AuthenticatedActor actor,
      @RequestBody Map<String, Object> body) {
    return Map.of("voucherId", vouchers.create(actor, body));
  }

  @PutMapping("/{voucherId}/active")
  public Map<String,Object> active(@AuthenticationPrincipal AuthenticatedActor actor,
      @PathVariable UUID voucherId, @RequestBody Map<String,Object> body) {
    Object value = body.get("active");
    if (!(value instanceof Boolean active)) {
      throw com.skillproof.backend.common.domain.BusinessException.badRequest("INVALID_ACTIVE_FLAG", "active must be a boolean");
    }
    vouchers.setActive(actor, voucherId, active);
    return Map.of("voucherId", voucherId, "active", active);
  }
}

package com.skillproof.backend.payment.api;

import com.skillproof.backend.commerce.domain.ProductType;
import com.skillproof.backend.payment.application.VoucherService;
import java.util.*;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/payments/vouchers")
public class VoucherController {
  private final VoucherService s;

  public VoucherController(VoucherService s) {
    this.s = s;
  }

  public record Active(boolean active) {}

  public record QuoteInput(ProductType productType, UUID productId, String code) {}

  @GetMapping("/orders/{id}/price-breakdown")
  public Map<String, Object> breakdown(Authentication a, @PathVariable UUID id) {
    return s.breakdown((UUID) a.getPrincipal(), id);
  }

  @PostMapping
  public UUID create(Authentication a, @RequestBody VoucherService.Create p) {
    return s.create((UUID) a.getPrincipal(), p);
  }

  @GetMapping
  public List<Map<String, Object>> list(
      Authentication a, @RequestParam ProductType type, @RequestParam UUID product) {
    return s.list((UUID) a.getPrincipal(), type, product);
  }

  @PutMapping("/{id}/active")
  public void active(Authentication a, @PathVariable UUID id, @RequestBody Active p) {
    s.active((UUID) a.getPrincipal(), id, p.active());
  }

  @PostMapping("/quote")
  public VoucherService.Quote quote(Authentication a, @RequestBody QuoteInput p) {
    return s.quote((UUID) a.getPrincipal(), p.productType(), p.productId(), p.code());
  }
}

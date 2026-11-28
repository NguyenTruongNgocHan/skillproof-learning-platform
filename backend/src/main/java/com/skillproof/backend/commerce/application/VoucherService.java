package com.skillproof.backend.commerce.application;

import com.skillproof.backend.common.application.RequestValues;
import com.skillproof.backend.common.domain.BusinessException;
import com.skillproof.backend.commerce.infrastructure.CommerceJdbcRepository;
import com.skillproof.backend.identity.domain.AuthenticatedActor;
import com.skillproof.backend.organization.application.PermissionService;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Administrator voucher configuration use case. */
@Service
public class VoucherService {
  private final CommerceJdbcRepository repository;
  private final PermissionService permissions;
  public VoucherService(CommerceJdbcRepository repository, PermissionService permissions) {
    this.repository = repository; this.permissions = permissions;
  }

  public List<Map<String,Object>> list(AuthenticatedActor actor) {
    permissions.requireAdmin(actor);
    return repository.vouchers();
  }

  @Transactional
  public void setActive(AuthenticatedActor actor, UUID voucherId, boolean active) {
    permissions.requireAdmin(actor);
    if (repository.setVoucherActive(voucherId, active) != 1) {
      throw BusinessException.notFound("VOUCHER_NOT_FOUND", "Voucher was not found");
    }
  }

  @Transactional
  public UUID create(AuthenticatedActor actor, Map<String, Object> body) {
    permissions.requireAdmin(actor);
    String type = RequestValues.requiredText(body, "discountType", 16);
    if (!List.of("FIXED", "PERCENT").contains(type)) throw BusinessException.badRequest("INVALID_DISCOUNT_TYPE", "Discount type must be FIXED or PERCENT");
    long value = RequestValues.longValue(body, "discountValue", 1, 1, Long.MAX_VALUE);
    if ("PERCENT".equals(type) && value > 100) throw BusinessException.badRequest("INVALID_DISCOUNT_VALUE", "Percent discount cannot exceed 100");
    return repository.createVoucher(actor.userId(), RequestValues.requiredText(body, "code", 64).toUpperCase(Locale.ROOT), type, value,
        optionalMaxRedemptions(body), instant(body, "startsAt"), instant(body, "endsAt"));
  }

  private Integer optionalMaxRedemptions(Map<String, Object> body) {
    long value = RequestValues.longValue(body, "maxRedemptions", -1, -1, Integer.MAX_VALUE);
    return value == -1 ? null : (int) value;
  }

  private java.time.Instant instant(Map<String, Object> body, String key) {
    Object value = body.get(key); if (value == null) return null;
    try { return java.time.Instant.parse(String.valueOf(value)); }
    catch (Exception ex) { throw BusinessException.badRequest("INVALID_" + key.toUpperCase(Locale.ROOT), key + " must be ISO-8601 UTC"); }
  }
}

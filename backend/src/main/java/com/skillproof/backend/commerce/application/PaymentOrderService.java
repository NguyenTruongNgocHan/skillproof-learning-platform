package com.skillproof.backend.commerce.application;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.skillproof.backend.common.application.RequestValues;
import com.skillproof.backend.common.domain.BusinessException;
import com.skillproof.backend.commerce.infrastructure.CommerceJdbcRepository;
import com.skillproof.backend.identity.domain.AuthenticatedActor;
import com.skillproof.backend.identity.domain.UserRole;
import com.skillproof.backend.identity.application.LearningAccountPolicy;
import java.time.Instant;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Checkout and payment-order query use cases. */
@Service
public class PaymentOrderService {
  private final CommerceJdbcRepository repository;
  private final PaymentGateway gateway;
  private final ObjectMapper json;
  public PaymentOrderService(CommerceJdbcRepository repository, PaymentGateway gateway, ObjectMapper json) {
    this.repository = repository; this.gateway = gateway; this.json = json;
  }

  @Transactional
  public Map<String, Object> createCourseOrder(AuthenticatedActor actor, UUID versionId, Map<String, Object> body) {
    requireLearner(actor);
    String key = idempotencyKey(body);
    UUID existing = repository.orderByIdempotency(actor.userId(), key);
    if (existing != null) {
      if (!versionId.equals(repository.orderVersion(existing))) throw BusinessException.conflict("IDEMPOTENCY_KEY_REUSED", "Key belongs to a different course");
      return Map.of("orderId", existing, "status", repository.order(existing).get("status"));
    }
    Map<String, Object> sale = repository.sale(versionId);
    if (!"PUBLISHED".equals(sale.get("version_status")) || !Boolean.TRUE.equals(sale.get("active"))) throw BusinessException.conflict("COURSE_NOT_FOR_SALE", "Course version is not available for enrollment");
    Instant now = Instant.now();
    Instant opens = asInstant(sale.get("enrollment_open_at"));
    Instant closes = asInstant(sale.get("enrollment_close_at"));
    if ((opens != null && now.isBefore(opens)) || (closes != null && !now.isBefore(closes))) throw BusinessException.conflict("ENROLLMENT_WINDOW_CLOSED", "Course enrollment is outside its sale window");
    String mode = String.valueOf(sale.get("access_mode"));
    if ("INVITE_ONLY".equals(mode) && !repository.hasAcceptedCourseInvitation(actor.userId(), versionId)) throw BusinessException.forbidden("INVITATION_REQUIRED", "An accepted invitation is required for this course");
    if ("RESTRICTED".equals(mode) && !repository.hasApprovedAccessRequest(actor.userId(), versionId)) throw BusinessException.forbidden("ACCESS_APPROVAL_REQUIRED", "An approved access request is required");
    long price = ((Number) sale.get("learning_price_minor")).longValue();
    if (price <= 0) throw BusinessException.badRequest("FREE_COURSE", "Enroll in this course without creating a payment order");
    UUID voucherId = null;
    long discount = 0;
    String code = RequestValues.optionalText(body, "voucherCode", 64);
    if (code != null) {
      Map<String, Object> voucher = repository.voucher(code.toUpperCase(Locale.ROOT));
      voucherId = (UUID) voucher.get("id");
      Object cap = voucher.get("max_redemptions");
      if (cap != null && repository.voucherUses(voucherId) >= ((Number) cap).intValue()) throw BusinessException.conflict("VOUCHER_EXHAUSTED", "Voucher has no remaining redemptions");
      long value = ((Number) voucher.get("discount_value")).longValue();
      discount = "PERCENT".equals(voucher.get("discount_type")) ? price * value / 100 : Math.min(price, value);
    }
    UUID orderId = repository.createOrder(actor.userId(), versionId, price - discount, String.valueOf(sale.get("currency")), key);
    if (voucherId != null) repository.redeem(voucherId, actor.userId(), orderId, discount);
    if (price == discount) {
      repository.settleComplimentary(orderId);
      return Map.of("orderId", orderId, "status", "PAID", "amountMinor", 0, "currency", sale.get("currency"));
    }
    return checkout(orderId, actor, price - discount, String.valueOf(sale.get("currency")));
  }

  @Transactional
  public Map<String, Object> createCertificateOrder(AuthenticatedActor actor, UUID versionId, Map<String, Object> body) {
    requireLearner(actor);
    String key = idempotencyKey(body);
    UUID existing = repository.orderByIdempotency(actor.userId(), key);
    if (existing != null) {
      if (!versionId.equals(repository.orderVersion(existing)) || !"CERTIFICATE_FEE".equals(repository.order(existing).get("order_type"))) throw BusinessException.conflict("IDEMPOTENCY_KEY_REUSED", "Key belongs to a different order");
      return Map.of("orderId", existing, "status", repository.order(existing).get("status"));
    }
    Map<String, Object> offering = repository.certificatePrice(versionId);
    if (!"APPROVED".equals(offering.get("program_status"))) throw BusinessException.conflict("CERTIFICATE_PROGRAM_NOT_APPROVED", "Certificate program is not approved");
    if (!repository.certificateFeeEligible(actor.userId(), versionId)) throw BusinessException.conflict("CERTIFICATE_NOT_ELIGIBLE", "Certificate fees can be paid after the system marks an enrollment eligible");
    if (repository.certificateFeePaid(actor.userId(), versionId)) throw BusinessException.conflict("CERTIFICATE_FEE_ALREADY_PAID", "The certificate fee has already been paid for this course version");
    long amount = ((Number) offering.get("certificate_price_minor")).longValue();
    if (amount <= 0) throw BusinessException.badRequest("CERTIFICATE_FEE_NOT_REQUIRED", "No certificate payment is required");
    return createGeneric(actor, versionId, null, "CERTIFICATE_FEE", amount, String.valueOf(offering.get("currency")), key);
  }

  @Transactional
  public Map<String, Object> createCommunityOrder(AuthenticatedActor actor, UUID contentId, Map<String, Object> body) {
    requireLearner(actor);
    String key = idempotencyKey(body);
    UUID existing = repository.orderByIdempotency(actor.userId(), key);
    if (existing != null) {
      if (!contentId.equals(repository.order(existing).get("community_content_id")) || !"COMMUNITY_ACCESS".equals(repository.order(existing).get("order_type"))) throw BusinessException.conflict("IDEMPOTENCY_KEY_REUSED", "Key belongs to a different order");
      return Map.of("orderId", existing, "status", repository.order(existing).get("status"));
    }
    Map<String, Object> offering = repository.communityPrice(contentId);
    long amount = ((Number) offering.get("access_price_minor")).longValue();
    if (amount <= 0) throw BusinessException.conflict("COMMUNITY_PRICE_INVALID", "Paid community content must have a positive price");
    return createGeneric(actor, null, contentId, "COMMUNITY_ACCESS", amount, "VND", key);
  }

  public Map<String, Object> get(AuthenticatedActor actor, UUID orderId) {
    Map<String, Object> order = repository.order(orderId);
    if (actor.role() != UserRole.ADMIN && !actor.userId().equals(order.get("learner_id"))) throw BusinessException.forbidden("PAYMENT_ORDER_OWNER_REQUIRED", "Payment order belongs to another learner");
    return order;
  }

  public java.util.List<Map<String,Object>> history(AuthenticatedActor actor,int limit,int offset) {
    requireLearner(actor);
    return repository.ordersForLearner(actor.userId(),Math.min(100,Math.max(1,limit)),Math.max(0,offset));
  }

  private Map<String, Object> createGeneric(AuthenticatedActor actor, UUID versionId, UUID communityId,
      String orderType, long amount, String currency, String key) {
    UUID orderId = repository.createGenericOrder(actor.userId(), versionId, communityId, orderType, amount, currency, key);
    return checkout(orderId, actor, amount, currency);
  }

  private Map<String, Object> checkout(UUID orderId, AuthenticatedActor actor, long amount, String currency) {
    PaymentGateway.Checkout result = gateway.create(orderId, actor.userId(), amount, currency);
    UUID transactionId = repository.createTransaction(orderId, result.provider(), result.providerTransactionId(), jsonText(result.request()), jsonText(result.response()));
    return Map.of("orderId", orderId, "transactionId", transactionId, "status", "PENDING", "amountMinor", amount,
        "currency", currency, "checkoutUrl", result.checkoutUrl());
  }

  private String idempotencyKey(Map<String, Object> body) {
    String key = RequestValues.requiredText(body, "idempotencyKey", 128);
    if (key.length() < 8) throw BusinessException.badRequest("INVALID_IDEMPOTENCY_KEY", "Idempotency key must contain at least 8 characters");
    return key;
  }
  private void requireLearner(AuthenticatedActor actor) {
    LearningAccountPolicy.requireLearningCapability(actor);
  }
  private Instant asInstant(Object value) {
    if (value == null) return null;
    if (value instanceof Instant instant) return instant;
    if (value instanceof java.sql.Timestamp timestamp) return timestamp.toInstant();
    if (value instanceof java.time.OffsetDateTime dateTime) return dateTime.toInstant();
    throw BusinessException.badRequest("INVALID_SALE_WINDOW", "Sale window timestamp could not be interpreted");
  }
  private String jsonText(Object value) {
    try { return json.writeValueAsString(value); }
    catch (Exception ex) { throw new IllegalStateException("Could not serialize payment provider payload", ex); }
  }
}

package com.skillproof.backend.payment.application;

import com.skillproof.backend.commerce.contract.ProductOfferQuery;
import com.skillproof.backend.commerce.domain.ProductType;
import com.skillproof.backend.common.exception.BadRequestException;
import com.skillproof.backend.common.exception.ConflictException;
import com.skillproof.backend.common.exception.NotFoundException;
import com.skillproof.backend.identity.contract.IdentityAccessQuery;
import com.skillproof.backend.payment.application.port.PaymentGateway;
import com.skillproof.backend.payment.infrastructure.persistence.PaymentOrderEntity;
import com.skillproof.backend.payment.infrastructure.persistence.PaymentOrderRepository;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PaymentOrderService {
  @org.springframework.beans.factory.annotation.Autowired
  private com.skillproof.backend.analytics.contract.MarketingJournal marketing;

  @org.springframework.beans.factory.annotation.Autowired private VoucherService vouchers;

  @org.springframework.beans.factory.annotation.Autowired
  private com.skillproof.backend.access.contract.PaymentEntitlementWriter paymentEntitlements;

  private final com.skillproof.backend.course.contract.CoursePlanQuery courses;
  private final com.skillproof.backend.access.contract.AccessEntitlementQuery entitlements;
  @jakarta.persistence.PersistenceContext private jakarta.persistence.EntityManager entityManager;
  private final PaymentOrderRepository orders;
  private final IdentityAccessQuery identities;
  private final ProductOfferQuery offers;
  private final PaymentGateway gateway;
  @org.springframework.beans.factory.annotation.Autowired
  private com.skillproof.backend.payment.infrastructure.zalopay.ZaloPayClient zaloPay;

  public PaymentOrderService(
      PaymentOrderRepository orders,
      IdentityAccessQuery identities,
      ProductOfferQuery offers,
      PaymentGateway gateway,
      com.skillproof.backend.course.contract.CoursePlanQuery courses,
      com.skillproof.backend.access.contract.AccessEntitlementQuery entitlements) {
    this.entitlements = entitlements;
    this.courses = courses;
    this.orders = orders;
    this.identities = identities;
    this.offers = offers;
    this.gateway = gateway;
  }

  public record Checkout(
      UUID orderId, String status, long amountVnd, Instant expiresAt, String checkoutUrl) {}

  @Transactional
  public Checkout create(UUID learner, ProductType type, UUID product, String key, String ip) {
    return create(learner, type, product, key, ip, null);
  }

  @Transactional
  public Checkout create(
      UUID learner, ProductType type, UUID product, String key, String ip, String voucherCode) {
    if (type == null || product == null)
      throw new BadRequestException("PRODUCT_REQUIRED", "Product type and ID required");
    if (!identities.isActiveLearner(learner)) {
      throw new AccessDeniedException("Active learner required");
    }
    if (key == null || !key.matches("[A-Za-z0-9_-]{8,100}")) {
      throw new BadRequestException("IDEMPOTENCY_KEY", "Use an 8–100 character idempotency key");
    }
    // Serialize create requests for this buyer, including absent-key races.
    identities.lockActiveAccount(learner);
    var existing = orders.findByLearnerIdAndIdempotencyKey(learner, key);
    if (existing.isPresent()) {
      var order = orders.lock(existing.get().getId()).orElseThrow();
      entityManager.refresh(order, jakarta.persistence.LockModeType.PESSIMISTIC_WRITE);
      if (!type.name().equals(order.getProductType()) || !product.equals(order.getProductId())) {
        throw new ConflictException("IDEMPOTENCY_REUSE", "Key already belongs to another product");
      }
      vouchers.verifyReplay(order.getId(), voucherCode);
      return checkout(order, ip);
    }
    var offer = offers.offer(type, product);
    if (type == ProductType.COURSE || type == ProductType.CERTIFICATION) {
      var item = courses.item(learner, product);
      courses
          .enrolledVersion(learner, item.courseId())
          .ifPresent(
              existingVersion -> {
                if (!product.equals(existingVersion)) {
                  throw new ConflictException(
                      "ENROLLMENT_PINNED", "An existing enrollment is pinned to another version");
                }
              });
    }
    if (!offer.available() || !offer.purchasable() || offer.priceVnd() < 5000) {
      throw new BadRequestException(
          "PRODUCT_NOT_PAYABLE", "Paid publicly purchasable product required");
    }
    if (entitlements.allowed(learner, type, product)) {
      throw new ConflictException(
          "PRODUCT_ALREADY_OWNED", "An effective entitlement already grants access");
    }
    if (type == ProductType.CERTIFICATION) {
      entitlements.require(learner, ProductType.COURSE, product);
    }
    Instant now = Instant.now();
    if (orders
        .findFirstByLearnerIdAndProductTypeAndProductIdAndStatusAndExpiresAtAfter(
            learner, type.name(), product, "PENDING", now)
        .isPresent()) {
      throw new ConflictException(
          "CHECKOUT_PENDING", "Use the existing pending order before starting another checkout");
    }
    UUID orderId = UUID.randomUUID();
    VoucherService.Quote discount = null;
    if (voucherCode != null && !voucherCode.isBlank())
      discount = vouchers.reserve(learner, type, product, voucherCode, offer.priceVnd(), orderId);
    long amount = discount == null ? offer.priceVnd() : discount.amountVnd();
    var order =
        new PaymentOrderEntity(
            orderId,
            learner,
            type.name(),
            product,
            key,
            amount,
            "PENDING",
            null,
            now,
            now.plusSeconds(900),
            null);
    order.setOrganizationId(offer.organizationId());
    if (amount == 0) {
      order.useProvider("VOUCHER", null);
      order.settle(
          com.skillproof.backend.payment.domain.PaymentStatus.PAID,
          "V" + orderId.toString().replace("-", "").substring(0, 31),
          now);
      orders.saveAndFlush(order);
      paymentEntitlements.grantPayment(learner, type, product, orderId);
      vouchers.consume(orderId);
    } else {
      if (zaloPay != null && zaloPay.enabled()) {
        String reference = com.skillproof.backend.payment.infrastructure.zalopay.ZaloPayClient
            .reference(orderId, now);
        order.useProvider("ZALOPAY", reference);
      }
      orders.saveAndFlush(order);
    }
    var result = checkout(order, ip);
    if (type == ProductType.COURSE || type == ProductType.CERTIFICATION) {
      marketing.conversion(learner, product, "CHECKOUT", order.getId());
      if (amount == 0) marketing.conversion(learner, product, "PAYMENT", order.getId());
    }
    return result;
  }

  private Checkout checkout(PaymentOrderEntity order, String ip) {
    order.expire(Instant.now());
    String url =
        "PENDING".equals(order.getStatus()) && order.getExpiresAt().isAfter(Instant.now())
            ? checkoutUrl(order, ip)
            : null;
    return new Checkout(
        order.getId(), order.getStatus(), order.getAmountVnd(), order.getExpiresAt(), url);
  }

  private String checkoutUrl(PaymentOrderEntity order, String ip) {
    if (!"ZALOPAY".equals(order.getProvider())) {
      return gateway.checkout(order.getId(), order.getAmountVnd(), order.getCreatedAt(),
          order.getExpiresAt(), ip);
    }
    if (order.getCheckoutUrl() == null) {
      order.setCheckoutUrl(zaloPay.create(order.getProviderReference(), order.getLearnerId(),
          order.getAmountVnd(), order.getCreatedAt()));
    }
    return order.getCheckoutUrl();
  }

  @Transactional(readOnly = true)
  public List<PaymentOrderEntity> mine(UUID learner) {
    requireLearner(learner);
    var rows = orders.findByLearnerIdOrderByCreatedAtDesc(learner);
    // Expiration is reconciled by the worker under row locks; reads project it without writes.
    return rows;
  }

  @Transactional(readOnly = true)
  public PaymentOrderEntity detail(UUID learner, UUID id) {
    requireLearner(learner);
    return orders
        .findById(id)
        .filter(o -> learner.equals(o.getLearnerId()))
        .orElseThrow(() -> new NotFoundException("ORDER_NOT_FOUND", "Order not found"));
  }

  private void requireLearner(UUID learner) {
    if (!identities.isActiveLearner(learner))
      throw new AccessDeniedException("Active learner required");
  }
}

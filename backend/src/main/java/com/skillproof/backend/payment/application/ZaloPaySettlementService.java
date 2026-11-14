package com.skillproof.backend.payment.application;

import com.skillproof.backend.access.contract.PaymentEntitlementWriter;
import com.skillproof.backend.analytics.contract.MarketingJournal;
import com.skillproof.backend.commerce.domain.ProductType;
import com.skillproof.backend.payment.domain.PaymentStatus;
import com.skillproof.backend.payment.infrastructure.persistence.PaymentOrderRepository;
import java.time.Instant;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ZaloPaySettlementService {
  public enum Result { ACCEPTED, INVALID_ORDER, INVALID_AMOUNT, INVALID_TRANSACTION, INVALID_STATE }

  private final PaymentOrderRepository orders;
  private final PaymentEntitlementWriter grants;
  private final VoucherService vouchers;
  private final MarketingJournal marketing;

  public ZaloPaySettlementService(PaymentOrderRepository orders, PaymentEntitlementWriter grants,
      VoucherService vouchers, MarketingJournal marketing) {
    this.orders = orders;
    this.grants = grants;
    this.vouchers = vouchers;
    this.marketing = marketing;
  }

  @Transactional
  public Result settle(String reference, long amount, String transaction, Instant paidAt) {
    if (reference == null || !reference.matches("[0-9]{6}_[0-9a-f]{32}")) {
      return Result.INVALID_ORDER;
    }
    // Parse the local UUID before locking, avoiding an unlocked entity in the persistence context.
    String raw = reference.substring(7);
    var id = java.util.UUID.fromString(raw.substring(0, 8) + "-" + raw.substring(8, 12) + "-"
        + raw.substring(12, 16) + "-" + raw.substring(16, 20) + "-" + raw.substring(20));
    var order = orders.lock(id).orElse(null);
    if (order == null || !"ZALOPAY".equals(order.getProvider())
        || !reference.equals(order.getProviderReference())) {
      return Result.INVALID_ORDER;
    }
    if (amount <= 0 || amount != order.getAmountVnd()) return Result.INVALID_AMOUNT;
    if (transaction == null || !transaction.matches("[1-9][0-9]{0,18}")) {
      return Result.INVALID_TRANSACTION;
    }
    if ("PAID".equals(order.getStatus())) {
      return transaction.equals(order.getProviderTransaction())
          ? Result.ACCEPTED : Result.INVALID_TRANSACTION;
    }
    if (!"PENDING".equals(order.getStatus()) && !"EXPIRED".equals(order.getStatus())) {
      return Result.INVALID_STATE;
    }
    if (paidAt == null || paidAt.isBefore(order.getCreatedAt().minusSeconds(1))
        || paidAt.isAfter(order.getExpiresAt()) || paidAt.isAfter(Instant.now().plusSeconds(60))) {
      return Result.INVALID_STATE;
    }
    order.settle(PaymentStatus.PAID, transaction, Instant.now());
    orders.saveAndFlush(order);
    var type = ProductType.valueOf(order.getProductType());
    grants.grantPayment(order.getLearnerId(), type, order.getProductId(), order.getId());
    vouchers.consume(order.getId());
    if (type == ProductType.COURSE || type == ProductType.CERTIFICATION) {
      marketing.conversion(order.getLearnerId(), order.getProductId(), "PAYMENT", order.getId());
    }
    return Result.ACCEPTED;
  }
}

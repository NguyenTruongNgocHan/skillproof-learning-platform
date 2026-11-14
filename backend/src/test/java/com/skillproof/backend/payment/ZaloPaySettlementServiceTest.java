package com.skillproof.backend.payment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

import com.skillproof.backend.access.contract.PaymentEntitlementWriter;
import com.skillproof.backend.analytics.contract.MarketingJournal;
import com.skillproof.backend.commerce.domain.ProductType;
import com.skillproof.backend.payment.application.VoucherService;
import com.skillproof.backend.payment.application.ZaloPaySettlementService;
import com.skillproof.backend.payment.infrastructure.persistence.PaymentOrderEntity;
import com.skillproof.backend.payment.infrastructure.persistence.PaymentOrderRepository;
import com.skillproof.backend.payment.infrastructure.zalopay.ZaloPayClient;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ZaloPaySettlementServiceTest {
  @Test
  void duplicateConfirmationDoesNotReapplyGrantOrVoucher() {
    var orders = mock(PaymentOrderRepository.class);
    var grants = mock(PaymentEntitlementWriter.class);
    var vouchers = mock(VoucherService.class);
    var service = new ZaloPaySettlementService(orders, grants, vouchers, mock(MarketingJournal.class));
    UUID orderId = UUID.randomUUID(), learner = UUID.randomUUID(), course = UUID.randomUUID();
    Instant now = Instant.now();
    String reference = ZaloPayClient.reference(orderId, now);
    var order = new PaymentOrderEntity(orderId, learner, "COURSE", course, "test-checkout",
        5000, "PENDING", null, now, now.plusSeconds(900), null);
    order.useProvider("ZALOPAY", reference);
    when(orders.lock(orderId)).thenReturn(Optional.of(order));
    assertThat(service.settle(reference, 4999, "123", now))
        .isEqualTo(ZaloPaySettlementService.Result.INVALID_AMOUNT);
    assertThat(service.settle(reference, 5000, "123", now))
        .isEqualTo(ZaloPaySettlementService.Result.ACCEPTED);
    assertThat(service.settle(reference, 5000, "123", now))
        .isEqualTo(ZaloPaySettlementService.Result.ACCEPTED);
    assertThat(service.settle(reference, 5000, "124", now))
        .isEqualTo(ZaloPaySettlementService.Result.INVALID_TRANSACTION);
    verify(grants).grantPayment(learner, ProductType.COURSE, course, orderId);
    verify(vouchers).consume(orderId);
  }
}

package com.skillproof.backend.commerce.infrastructure;

import java.util.UUID;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class PaymentExpiryWorker {
  private final CommerceJdbcRepository repository;

  public PaymentExpiryWorker(CommerceJdbcRepository repository) {
    this.repository = repository;
  }

  @Scheduled(fixedDelayString = "${skillproof.payment.expiry-poll-ms:60000}")
  @Transactional
  public void expireOrders() {
    for (UUID orderId : repository.expirePendingOrders()) {
      repository.releaseVoucherReservation(orderId);
    }
  }
}

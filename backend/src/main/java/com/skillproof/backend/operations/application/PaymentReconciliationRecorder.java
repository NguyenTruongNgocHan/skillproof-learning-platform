package com.skillproof.backend.operations.application;

import com.skillproof.backend.operations.infrastructure.ReconciliationJdbcRepository;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Commits authenticated provider mismatch evidence even when the callback transaction is rejected. */
@Service
public class PaymentReconciliationRecorder {
  private final ReconciliationJdbcRepository repository;

  public PaymentReconciliationRecorder(ReconciliationJdbcRepository repository) { this.repository=repository; }

  @Transactional(propagation=Propagation.REQUIRES_NEW)
  public void record(String externalReference,UUID transaction,Map<String,Object> safeSnapshot) {
    repository.recordPaymentMismatch(externalReference,transaction,safeSnapshot);
  }
}

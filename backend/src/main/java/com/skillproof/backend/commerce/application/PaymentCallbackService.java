package com.skillproof.backend.commerce.application;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.skillproof.backend.common.domain.BusinessException;
import com.skillproof.backend.commerce.infrastructure.CommerceJdbcRepository;
import com.skillproof.backend.operations.application.PaymentReconciliationRecorder;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Verifies and settles provider callbacks; HTTP routing is kept in a dedicated API adapter. */
@Service
public class PaymentCallbackService {
  private final CommerceJdbcRepository repository;
  private final PaymentGateway gateway;
  private final ObjectMapper json;
  private final PaymentReconciliationRecorder reconciliation;
  public PaymentCallbackService(CommerceJdbcRepository repository, PaymentGateway gateway, ObjectMapper json,
      PaymentReconciliationRecorder reconciliation) {
    this.repository = repository; this.gateway = gateway; this.json = json; this.reconciliation=reconciliation;
  }

  @Transactional
  public void settleZaloPayCallback(String raw, String signature) {
    if (!gateway.verifyCallback(raw, signature)) throw BusinessException.unauthorized("INVALID_PAYMENT_SIGNATURE", "Payment callback signature is invalid");
    try {
      Map<?, ?> envelope = json.readValue(raw, Map.class);
      Map<?, ?> payload = json.readValue(String.valueOf(envelope.get("data")), Map.class);
      String externalReference=String.valueOf(payload.get("app_trans_id"));
      UUID transaction = repository.transactionByRef(externalReference);
      Map<String,Object> safeSnapshot=new LinkedHashMap<>();
      safeSnapshot.put("amount",payload.get("amount"));safeSnapshot.put("status",payload.get("status"));safeSnapshot.put("providerTransactionId",payload.get("zp_trans_id"));
      if (transaction == null) {
        reconciliation.record(externalReference,null,safeSnapshot);
        throw BusinessException.notFound("PAYMENT_TRANSACTION_NOT_FOUND", "Payment transaction does not exist");
      }
      UUID order = repository.transactionOrder(transaction);
      if (!(payload.get("amount") instanceof Number amount) || amount.longValue() != repository.orderAmount(order)) {
        reconciliation.record(externalReference,transaction,safeSnapshot);
        throw BusinessException.badRequest("PAYMENT_AMOUNT_MISMATCH", "Callback amount does not match payment order");
      }
      Object providerReference = payload.get("zp_trans_id");
      Object rawStatus = payload.get("status");
      boolean paid = rawStatus instanceof Number status && status.intValue() == 1;
      if (paid && (providerReference == null || String.valueOf(providerReference).isBlank())) {
        reconciliation.record(externalReference,transaction,safeSnapshot);
        throw BusinessException.badRequest("PAYMENT_PROVIDER_REFERENCE_MISSING", "A successful callback must include ZaloPay transaction ID");
      }
      String callbackId = providerReference == null ? String.valueOf(payload.get("app_trans_id")) : String.valueOf(providerReference);
      repository.callbackEvent(callbackId, transaction, true, String.valueOf(envelope.get("data")), "RECEIVED");
      repository.settle(order, transaction, paid, String.valueOf(envelope.get("data")), providerReference == null ? null : String.valueOf(providerReference));
      repository.markCallbackProcessed(callbackId);
    } catch (BusinessException ex) { throw ex; }
    catch (Exception ex) { throw BusinessException.badRequest("INVALID_PAYMENT_CALLBACK", "Payment callback payload is invalid"); }
  }
}

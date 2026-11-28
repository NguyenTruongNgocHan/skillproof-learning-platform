package com.skillproof.backend.commerce.application;

import java.util.Map;

public interface RefundGateway {
  Map<String,Object> submit(String merchantRefundId,String providerTransactionId,long amountMinor,String description);
  RefundStatus query(String merchantRefundId);
  enum RefundStatus { PROCESSING, SUCCEEDED, FAILED }
}

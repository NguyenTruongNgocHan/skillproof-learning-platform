package com.skillproof.backend.certification.api.model;

import java.util.LinkedHashMap;
import java.util.Map;

public record ChainTransactionRequest(String transactionHash, String tokenId) {
  public Map<String, Object> toValues() {
    Map<String, Object> values = new LinkedHashMap<>();
    values.put("transactionHash", transactionHash); values.put("tokenId", tokenId);
    return values;
  }
}

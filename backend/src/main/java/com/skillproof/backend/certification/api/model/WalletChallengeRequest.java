package com.skillproof.backend.certification.api.model;

import java.util.LinkedHashMap;
import java.util.Map;

public record WalletChallengeRequest(String walletAddress, String chainId) {
  public Map<String, Object> toValues() {
    Map<String, Object> values = new LinkedHashMap<>();
    values.put("walletAddress", walletAddress); values.put("chainId", chainId);
    return values;
  }
}

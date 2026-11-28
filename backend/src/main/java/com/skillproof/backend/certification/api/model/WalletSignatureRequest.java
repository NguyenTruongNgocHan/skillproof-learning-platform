package com.skillproof.backend.certification.api.model;

import java.util.LinkedHashMap;
import java.util.Map;

public record WalletSignatureRequest(String challenge, String signature) {
  public Map<String, Object> toValues() {
    Map<String, Object> values = new LinkedHashMap<>();
    values.put("challenge", challenge); values.put("signature", signature);
    return values;
  }
}

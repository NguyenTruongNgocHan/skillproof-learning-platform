package com.skillproof.backend.certification.api.model;

import java.util.LinkedHashMap;
import java.util.Map;

public record DecisionRequest(Boolean approved, String reason) {
  public Map<String, Object> toValues() {
    Map<String, Object> values = new LinkedHashMap<>();
    values.put("approved", approved); values.put("reason", reason);
    return values;
  }
}

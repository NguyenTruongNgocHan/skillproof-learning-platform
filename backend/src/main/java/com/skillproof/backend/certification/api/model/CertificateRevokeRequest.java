package com.skillproof.backend.certification.api.model;

import java.util.LinkedHashMap;
import java.util.Map;

public record CertificateRevokeRequest(String reason) {
  public Map<String, Object> toValues() {
    Map<String, Object> values = new LinkedHashMap<>(); values.put("reason", reason); return values;
  }
}

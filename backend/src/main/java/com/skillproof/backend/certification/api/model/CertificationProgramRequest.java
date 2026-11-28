package com.skillproof.backend.certification.api.model;

import java.util.LinkedHashMap;
import java.util.Map;

public record CertificationProgramRequest(Map<String, Object> credentialTemplate) {
  public Map<String, Object> toValues() {
    Map<String, Object> values = new LinkedHashMap<>();
    values.put("credentialTemplate", credentialTemplate);
    return values;
  }
}

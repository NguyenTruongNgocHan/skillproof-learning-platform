package com.skillproof.backend.course.api.model;

import java.util.LinkedHashMap;
import java.util.Map;

public record CourseReviewDecisionRequest(Boolean approved, String reason) {
  public Map<String, Object> toValues() {
    Map<String, Object> values = new LinkedHashMap<>();
    values.put("approved", approved); values.put("reason", reason);
    return values;
  }
}

package com.skillproof.backend.course.api.model;

import java.util.LinkedHashMap;
import java.util.Map;

public record ModuleCreateRequest(Integer position, String title, String description) {
  public Map<String, Object> toValues() {
    Map<String, Object> values = new LinkedHashMap<>();
    values.put("position", position); values.put("title", title); values.put("description", description);
    return values;
  }
}

package com.skillproof.backend.course.api.model;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

public record LessonResourceCreateRequest(UUID libraryResourceId, String resourceLabel, Integer position,
    Boolean requiredForCompletion) {
  public Map<String, Object> toValues() {
    Map<String, Object> values = new LinkedHashMap<>();
    values.put("libraryResourceId", libraryResourceId); values.put("resourceLabel", resourceLabel);
    values.put("position", position); values.put("requiredForCompletion", requiredForCompletion);
    return values;
  }
}

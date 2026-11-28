package com.skillproof.backend.course.api.model;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

public record LessonCreateRequest(Integer position, String title, String body, Boolean requiredForCompletion,
    UUID libraryResourceId, String resourceLabel, Map<String, Object> initialQuiz,
    Map<String, Object> initialAssignment) {
  public Map<String, Object> toValues() {
    Map<String, Object> values = new LinkedHashMap<>();
    values.put("position", position); values.put("title", title); values.put("body", body);
    values.put("requiredForCompletion", requiredForCompletion); values.put("libraryResourceId", libraryResourceId);
    values.put("resourceLabel", resourceLabel); values.put("initialQuiz", initialQuiz); values.put("initialAssignment", initialAssignment);
    return values;
  }
}

package com.skillproof.backend.course.api.model;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

public record CourseCreateRequest(UUID organizationId, String slug, String title, String summary,
    String description, UUID coverMediaAssetId, Integer learningDurationDays, Integer certificationDeadlineDays,
    Integer completionMinLessonPercent, Boolean certificateEnabled, Long priceMinor, String currency) {
  public Map<String, Object> toValues() {
    Map<String, Object> values = new LinkedHashMap<>();
    values.put("organizationId", organizationId); values.put("slug", slug); values.put("title", title);
    values.put("summary", summary); values.put("description", description); values.put("coverMediaAssetId", coverMediaAssetId);
    values.put("learningDurationDays", learningDurationDays); values.put("certificationDeadlineDays", certificationDeadlineDays);
    values.put("completionMinLessonPercent", completionMinLessonPercent); values.put("certificateEnabled", certificateEnabled);
    values.put("priceMinor", priceMinor); values.put("currency", currency);
    return values;
  }
}

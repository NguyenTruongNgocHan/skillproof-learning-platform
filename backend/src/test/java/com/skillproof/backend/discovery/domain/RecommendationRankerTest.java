package com.skillproof.backend.discovery.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class RecommendationRankerTest {
  @Test
  void combinesProfileAndBehaviorSignalsForPersonalizedResults() {
    List<Map<String, Object>> rows = new ArrayList<>(List.of(
        row("course-a", 10, 0, 1), row("course-b", 0, 10, 10)));
    RecommendationRanker.rank(rows, true, "test-v1");
    assertEquals("course-a", rows.getFirst().get("course_id"));
    assertEquals(0.565, (double) rows.getFirst().get("score"), 0.00001);
    assertEquals("test-v1", ((Map<?, ?>) rows.getFirst().get("explanation")).get("modelVersion"));
  }

  @Test
  void usesOnlyPopularityWhenPersonalizationIsDisabled() {
    List<Map<String, Object>> rows = new ArrayList<>(List.of(
        row("course-a", 10, 10, 1), row("course-b", 0, 0, 10)));
    RecommendationRanker.rank(rows, false, "test-v1");
    assertEquals("course-b", rows.getFirst().get("course_id"));
    assertFalse((Boolean) ((Map<?, ?>) rows.getFirst().get("explanation")).get("matchedProfile"));
  }

  private Map<String, Object> row(String id, double content, double collaborative, double popularity) {
    Map<String, Object> row = new LinkedHashMap<>();
    row.put("course_id", id);
    row.put("content_score", content);
    row.put("collab_score", collaborative);
    row.put("popularity_score", popularity);
    return row;
  }
}

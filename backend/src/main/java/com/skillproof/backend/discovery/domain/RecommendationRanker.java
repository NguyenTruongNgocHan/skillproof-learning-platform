package com.skillproof.backend.discovery.domain;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Pure ranking policy; repository inputs are normalized before combining signals. */
public final class RecommendationRanker {
  private RecommendationRanker() {}

  public static void rank(List<Map<String, Object>> rows, boolean personalized, String modelVersion) {
    double maxContent = rows.stream().mapToDouble(row -> number(row.get("content_score"))).max().orElse(0);
    double maxCollaborative = rows.stream().mapToDouble(row -> number(row.get("collab_score"))).max().orElse(0);
    double maxPopularity = rows.stream().mapToDouble(row -> number(row.get("popularity_score"))).max().orElse(0);
    for (Map<String, Object> row : rows) {
      double content = normalize(row.get("content_score"), maxContent);
      double collaborative = normalize(row.get("collab_score"), maxCollaborative);
      double popularity = normalize(row.get("popularity_score"), maxPopularity);
      double score = personalized
          ? 0.55 * content + 0.30 * collaborative + 0.15 * popularity
          : popularity;
      row.put("score", score);
      Map<String, Object> explanation = new LinkedHashMap<>();
      explanation.put("modelVersion", modelVersion);
      explanation.put("matchedProfile", content > 0);
      explanation.put("collaborativeSignal", collaborative > 0);
      explanation.put("popularitySignal", popularity > 0);
      row.put("explanation", explanation);
    }
    rows.sort(Comparator.<Map<String, Object>>comparingDouble(row -> number(row.get("score"))).reversed()
        .thenComparing(row -> String.valueOf(row.get("course_id") != null
            ? row.get("course_id") : row.get("resource_id"))));
  }

  private static double normalize(Object value, double max) {
    return max <= 0 ? 0 : Math.max(0, number(value)) / max;
  }

  private static double number(Object value) {
    return value instanceof Number number ? number.doubleValue() : 0;
  }
}

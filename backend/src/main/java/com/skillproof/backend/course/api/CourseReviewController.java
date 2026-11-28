package com.skillproof.backend.course.api;

import com.skillproof.backend.course.api.model.CourseReviewDecisionRequest;
import com.skillproof.backend.course.application.CourseReviewService;
import com.skillproof.backend.identity.domain.AuthenticatedActor;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin")
public class CourseReviewController {
  private final CourseReviewService review;
  public CourseReviewController(CourseReviewService review) { this.review = review; }

  @GetMapping("/course-version-review-queue")
  public List<Map<String, Object>> queue(@AuthenticationPrincipal AuthenticatedActor actor) {
    return review.queue(actor);
  }

  @PostMapping("/course-versions/{versionId}/review")
  public Map<String, Object> decide(@AuthenticationPrincipal AuthenticatedActor actor,
      @PathVariable UUID versionId, @RequestBody CourseReviewDecisionRequest request) {
    review.decide(actor, versionId, request.toValues());
    return Map.of("reviewed", true);
  }
}

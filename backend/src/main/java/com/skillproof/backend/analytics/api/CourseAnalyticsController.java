package com.skillproof.backend.analytics.api;

import com.skillproof.backend.analytics.application.CourseAnalyticsService;
import java.time.Instant;
import java.util.*;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/analytics/courses")
public class CourseAnalyticsController {
  private final CourseAnalyticsService s;

  public CourseAnalyticsController(CourseAnalyticsService s) {
    this.s = s;
  }

  @GetMapping("/{id}")
  public Map<String, Object> read(
      Authentication a,
      @PathVariable UUID id,
      @RequestParam Instant from,
      @RequestParam Instant to) {
    return s.read((UUID) a.getPrincipal(), id, from, to);
  }
}

package com.skillproof.backend.course.api;

import com.skillproof.backend.course.application.CourseCatalogService;
import com.skillproof.backend.identity.domain.AuthenticatedActor;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class CourseCatalogController {
  private final CourseCatalogService catalog;
  public CourseCatalogController(CourseCatalogService catalog) { this.catalog = catalog; }

  @GetMapping("/courses")
  public List<Map<String, Object>> courses(@RequestParam(required = false) String q,
      @RequestParam(defaultValue = "30") int limit, @RequestParam(defaultValue = "0") int offset) {
    return catalog.catalog(q, limit, offset);
  }

  @GetMapping("/course-versions/{versionId}/outline")
  public Map<String, Object> outline(@AuthenticationPrincipal AuthenticatedActor actor,
      @PathVariable UUID versionId) {
    return catalog.outline(actor, versionId);
  }
}

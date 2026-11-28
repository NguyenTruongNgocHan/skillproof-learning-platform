package com.skillproof.backend.operations.api;

import com.skillproof.backend.identity.domain.AuthenticatedActor;
import com.skillproof.backend.operations.application.AnalyticsService;
import java.util.Map;
import java.util.UUID;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController @RequestMapping("/api/v1")
public class AnalyticsController {
  private final AnalyticsService service;
  public AnalyticsController(AnalyticsService service){this.service=service;}
  @GetMapping("/admin/analytics/overview") public Map<String,Object> overview(@AuthenticationPrincipal AuthenticatedActor actor){return service.overview(actor);}
  @GetMapping("/admin/analytics/learning-activity") public Map<String,Object> activity(@AuthenticationPrincipal AuthenticatedActor actor){return service.activity(actor);}
  @GetMapping("/courses/{courseId}/analytics") public Map<String,Object> course(@AuthenticationPrincipal AuthenticatedActor actor,@PathVariable UUID courseId){return service.course(actor,courseId);}
}

package com.skillproof.backend.recommendation.api;

import com.skillproof.backend.recommendation.application.ResearchDataService;
import java.time.Instant;
import java.util.*;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
public class ResearchController {
  private final ResearchDataService s;

  public ResearchController(ResearchDataService s) {
    this.s = s;
  }

  public record Goal(UUID skillId, int targetLevel) {}

  public record Feedback(String type, UUID actionId) {}

  public record View(UUID actionId) {}

  @PostMapping("/community/{id}/view")
  public void view(Authentication a, @PathVariable UUID id, @RequestBody View v) {
    s.viewed((UUID) a.getPrincipal(), id, v.actionId());
  }

  @PostMapping("/me/learning-goals")
  public UUID goal(Authentication a, @RequestBody Goal g) {
    return s.goal((UUID) a.getPrincipal(), g.skillId(), g.targetLevel());
  }

  @GetMapping("/me/recommendations")
  public Map<String, Object> recommend(Authentication a) {
    return s.recommend((UUID) a.getPrincipal());
  }

  @PostMapping("/recommendation-items/{id}/events")
  public void feedback(Authentication a, @PathVariable UUID id, @RequestBody Feedback f) {
    s.response((UUID) a.getPrincipal(), id, f.type(), f.actionId());
  }

  @GetMapping("/admin/research/export")
  public Map<String, Object> export(
      Authentication a, @RequestParam Instant cutoff, @RequestParam(defaultValue = "0") int page) {
    return s.export((UUID) a.getPrincipal(), cutoff, page);
  }
}

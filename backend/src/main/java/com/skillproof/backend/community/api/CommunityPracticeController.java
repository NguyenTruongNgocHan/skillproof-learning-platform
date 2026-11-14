package com.skillproof.backend.community.api;

import com.skillproof.backend.community.application.CommunityPracticeService;
import java.util.*;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/community")
public class CommunityPracticeController {
  private final CommunityPracticeService s;

  public CommunityPracticeController(CommunityPracticeService s) {
    this.s = s;
  }

  public record Answer(UUID questionId, UUID optionId) {}

  public record Rating(int rating) {}

  public record Visibility(String status, String reason) {}

  @GetMapping
  public List<Map<String, Object>> list(@RequestParam(defaultValue = "0") int page) {
    return s.discover(page);
  }

  @PostMapping("/revisions")
  public UUID draft(Authentication a, @RequestBody CommunityPracticeService.Draft d) {
    return s.draft((UUID) a.getPrincipal(), d);
  }

  @PostMapping("/revisions/{id}/publish")
  public void publish(Authentication a, @PathVariable UUID id) {
    s.publish((UUID) a.getPrincipal(), id);
  }

  @PostMapping("/revisions/{id}/attempts")
  public UUID start(Authentication a, @PathVariable UUID id) {
    return s.start((UUID) a.getPrincipal(), id);
  }

  @GetMapping("/attempts/{id}")
  public Map<String, Object> attempt(Authentication a, @PathVariable UUID id) {
    return s.attempt((UUID) a.getPrincipal(), id);
  }

  @PutMapping("/attempts/{id}/answer")
  public void answer(Authentication a, @PathVariable UUID id, @RequestBody Answer r) {
    s.answer((UUID) a.getPrincipal(), id, r.questionId(), r.optionId());
  }

  @PostMapping("/attempts/{id}/submit")
  public Map<String, Object> submit(Authentication a, @PathVariable UUID id) {
    return s.finish((UUID) a.getPrincipal(), id);
  }

  @PutMapping("/{id}/rating")
  public void rate(Authentication a, @PathVariable UUID id, @RequestBody Rating r) {
    s.rate((UUID) a.getPrincipal(), id, r.rating());
  }

  @PutMapping("/{id}/visibility")
  public void visibility(Authentication a, @PathVariable UUID id, @RequestBody Visibility r) {
    s.visibility((UUID) a.getPrincipal(), id, r.status(), r.reason());
  }
}

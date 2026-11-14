package com.skillproof.backend.course.api;

import com.skillproof.backend.course.application.CourseWorkspaceDetailService;
import java.util.*;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/workspace")
public class CourseWorkspaceDetailController {
  private final CourseWorkspaceDetailService s;

  public CourseWorkspaceDetailController(CourseWorkspaceDetailService s) {
    this.s = s;
  }

  public record Objective(
      UUID moduleId, UUID lessonId, String objective, Integer estimatedMinutes) {}

  public record Skill(UUID skillId, double weight) {}

  @GetMapping("/organizations/{org}/courses")
  public List<Map<String, Object>> list(Authentication a, @PathVariable UUID org) {
    return s.directory((UUID) a.getPrincipal(), org);
  }

  @GetMapping("/course-versions/{id}")
  public Map<String, Object> detail(Authentication a, @PathVariable UUID id) {
    return s.detail((UUID) a.getPrincipal(), id);
  }

  @PutMapping("/course-versions/{id}/objectives")
  public void objective(Authentication a, @PathVariable UUID id, @RequestBody Objective o) {
    s.objectives(
        (UUID) a.getPrincipal(),
        id,
        o.moduleId(),
        o.lessonId(),
        o.objective(),
        o.estimatedMinutes());
  }

  @PutMapping("/course-versions/{id}/skills")
  public void skill(Authentication a, @PathVariable UUID id, @RequestBody Skill r) {
    s.skill((UUID) a.getPrincipal(), id, r.skillId(), r.weight());
  }
}

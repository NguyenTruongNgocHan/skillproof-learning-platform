package com.skillproof.backend.assignment.api;

import com.skillproof.backend.assignment.application.AssignmentAuthoringService;
import com.skillproof.backend.identity.domain.AuthenticatedActor;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import java.util.List;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Organizer endpoints for assignment and rubric authoring. */
@RestController
@RequestMapping("/api/v1")
public class AssignmentAuthoringController {
  private final AssignmentAuthoringService authoring;

  public AssignmentAuthoringController(AssignmentAuthoringService authoring) {
    this.authoring = authoring;
  }

  @GetMapping("/course-versions/{versionId}/assignments")
  public List<Map<String,Object>> list(@AuthenticationPrincipal AuthenticatedActor actor, @PathVariable UUID versionId) {
    return authoring.list(actor, versionId);
  }

  @GetMapping("/assignments/{assignmentId}/rubric")
  public List<Map<String,Object>> rubric(@AuthenticationPrincipal AuthenticatedActor actor, @PathVariable UUID assignmentId) {
    return authoring.rubric(actor, assignmentId);
  }

  @PostMapping("/course-versions/{versionId}/assignments")
  @ResponseStatus(HttpStatus.CREATED)
  public Map<String, Object> create(@AuthenticationPrincipal AuthenticatedActor actor,
      @PathVariable UUID versionId, @RequestBody Map<String, Object> body) {
    return Map.of("id", authoring.create(actor, versionId, body));
  }

  @PostMapping("/assignments/{assignmentId}/rubric")
  @ResponseStatus(HttpStatus.CREATED)
  public Map<String, Object> addCriterion(@AuthenticationPrincipal AuthenticatedActor actor,
      @PathVariable UUID assignmentId, @RequestBody Map<String, Object> body) {
    return Map.of("id", authoring.addCriterion(actor, assignmentId, body));
  }

  @PutMapping("/assignments/{assignmentId}")
  public Map<String,Object> update(@AuthenticationPrincipal AuthenticatedActor actor,@PathVariable UUID assignmentId,
      @RequestBody Map<String,Object> body) {
    authoring.update(actor,assignmentId,body);return Map.of("updated",true);
  }

  @DeleteMapping("/assignments/{assignmentId}")
  public Map<String,Object> delete(@AuthenticationPrincipal AuthenticatedActor actor,@PathVariable UUID assignmentId) {
    authoring.delete(actor,assignmentId);return Map.of("deleted",true);
  }

  @PutMapping("/assignments/{assignmentId}/rubric/{criterionId}")
  public Map<String,Object> updateCriterion(@AuthenticationPrincipal AuthenticatedActor actor,@PathVariable UUID assignmentId,
      @PathVariable UUID criterionId,@RequestBody Map<String,Object> body) {
    authoring.updateCriterion(actor,assignmentId,criterionId,body);return Map.of("updated",true);
  }

  @DeleteMapping("/assignments/{assignmentId}/rubric/{criterionId}")
  public Map<String,Object> deleteCriterion(@AuthenticationPrincipal AuthenticatedActor actor,@PathVariable UUID assignmentId,
      @PathVariable UUID criterionId) {
    authoring.deleteCriterion(actor,assignmentId,criterionId);return Map.of("deleted",true);
  }
}

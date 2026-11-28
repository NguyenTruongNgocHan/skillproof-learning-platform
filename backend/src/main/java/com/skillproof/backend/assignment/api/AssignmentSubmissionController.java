package com.skillproof.backend.assignment.api;

import com.skillproof.backend.assignment.application.AssignmentSubmissionService;
import com.skillproof.backend.identity.domain.AuthenticatedActor;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Learner endpoints for submitting work and viewing submission history. */
@RestController
@RequestMapping("/api/v1")
public class AssignmentSubmissionController {
  private final AssignmentSubmissionService submissions;

  public AssignmentSubmissionController(AssignmentSubmissionService submissions) {
    this.submissions = submissions;
  }

  @GetMapping("/enrollments/{enrollmentId}/assignments")
  public List<Map<String,Object>> available(@AuthenticationPrincipal AuthenticatedActor actor,
      @PathVariable UUID enrollmentId) {
    return submissions.available(actor, enrollmentId);
  }

  @GetMapping("/assignments/{assignmentId}/enrollments/{enrollmentId}/rubric")
  public List<Map<String,Object>> rubric(@AuthenticationPrincipal AuthenticatedActor actor,
      @PathVariable UUID assignmentId, @PathVariable UUID enrollmentId) {
    return submissions.rubric(actor, assignmentId, enrollmentId);
  }

  @PostMapping("/assignments/{assignmentId}/submissions")
  @ResponseStatus(HttpStatus.CREATED)
  public Map<String, Object> submit(@AuthenticationPrincipal AuthenticatedActor actor,
      @PathVariable UUID assignmentId, @RequestBody Map<String, Object> body) {
    return Map.of("id", submissions.submit(actor, assignmentId, body));
  }

  @GetMapping("/enrollments/{enrollmentId}/assignment-submissions")
  public List<Map<String, Object>> mine(@AuthenticationPrincipal AuthenticatedActor actor,
      @PathVariable UUID enrollmentId) {
    return submissions.mySubmissions(actor, enrollmentId);
  }
}

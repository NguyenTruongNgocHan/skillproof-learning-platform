package com.skillproof.backend.assignment.api;

import com.skillproof.backend.assignment.application.AssignmentGradingService;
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

/** Course-scoped organizer endpoints for grading assignment submissions. */
@RestController
@RequestMapping("/api/v1")
public class AssignmentGradingController {
  private final AssignmentGradingService grading;

  public AssignmentGradingController(AssignmentGradingService grading) {
    this.grading = grading;
  }

  @GetMapping("/courses/{courseId}/assignment-grading-queue")
  public List<Map<String, Object>> queue(@AuthenticationPrincipal AuthenticatedActor actor,
      @PathVariable UUID courseId) {
    return grading.queue(actor, courseId);
  }

  @GetMapping("/assignments/{assignmentId}/submissions")
  public List<Map<String,Object>> submissions(@AuthenticationPrincipal AuthenticatedActor actor,
      @PathVariable UUID assignmentId) {
    return grading.assignmentSubmissions(actor, assignmentId);
  }

  @GetMapping("/assignment-submissions/{submissionId}/criterion-grades")
  public List<Map<String,Object>> criterionGrades(@AuthenticationPrincipal AuthenticatedActor actor,
      @PathVariable UUID submissionId) {
    return grading.criterionGrades(actor, submissionId);
  }

  @PostMapping("/assignment-submissions/{submissionId}/grade")
  public Map<String, Object> grade(@AuthenticationPrincipal AuthenticatedActor actor,
      @PathVariable UUID submissionId, @RequestBody Map<String, Object> body) {
    grading.grade(actor, submissionId, body);
    return Map.of("graded", true);
  }
}

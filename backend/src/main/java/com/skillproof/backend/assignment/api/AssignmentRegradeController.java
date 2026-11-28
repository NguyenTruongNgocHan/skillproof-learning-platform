package com.skillproof.backend.assignment.api;

import com.skillproof.backend.assignment.application.AssignmentRegradeService;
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

@RestController
@RequestMapping("/api/v1")
public class AssignmentRegradeController {
  private final AssignmentRegradeService service;

  public AssignmentRegradeController(AssignmentRegradeService service) {
    this.service = service;
  }

  @PostMapping("/assignment-submissions/{submissionId}/regrade-requests")
  @ResponseStatus(HttpStatus.CREATED)
  public Map<String, Object> request(@AuthenticationPrincipal AuthenticatedActor actor,
      @PathVariable UUID submissionId, @RequestBody Map<String, Object> body) {
    return Map.of("requestId", service.request(actor, submissionId, body), "status", "PENDING");
  }

  @GetMapping("/courses/{courseId}/assignment-regrade-queue")
  public List<Map<String, Object>> queue(@AuthenticationPrincipal AuthenticatedActor actor,
      @PathVariable UUID courseId) {
    return service.queue(actor, courseId);
  }

  @PostMapping("/assignment-regrade-requests/{requestId}/decision")
  public Map<String, Object> decide(@AuthenticationPrincipal AuthenticatedActor actor,
      @PathVariable UUID requestId, @RequestBody Map<String, Object> body) {
    service.decide(actor, requestId, body);
    return Map.of("decided", true);
  }

  @GetMapping("/assignment-submissions/{submissionId}/grade-history")
  public List<Map<String, Object>> history(@AuthenticationPrincipal AuthenticatedActor actor,
      @PathVariable UUID submissionId) {
    return service.history(actor, submissionId);
  }
}

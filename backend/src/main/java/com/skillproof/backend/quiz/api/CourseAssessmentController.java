package com.skillproof.backend.quiz.api;

import com.skillproof.backend.identity.domain.AuthenticatedActor;
import com.skillproof.backend.quiz.application.AssessmentAttemptService;
import com.skillproof.backend.quiz.application.AssessmentAuthoringService;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** HTTP endpoints for final assessment configuration and attempts. */
@RestController
@RequestMapping("/api/v1")
public class CourseAssessmentController {
  private final AssessmentAuthoringService authoring;
  private final AssessmentAttemptService attempts;

  public CourseAssessmentController(AssessmentAuthoringService authoring, AssessmentAttemptService attempts) {
    this.authoring = authoring;
    this.attempts = attempts;
  }

  @PostMapping("/course-versions/{versionId}/assessments")
  @ResponseStatus(HttpStatus.CREATED)
  public Map<String, Object> create(@AuthenticationPrincipal AuthenticatedActor actor,
      @PathVariable UUID versionId, @RequestBody Map<String, Object> body) {
    return Map.of("id", authoring.create(actor, versionId, body));
  }

  @GetMapping("/course-versions/{versionId}/assessments")
  public java.util.List<Map<String,Object>> list(@AuthenticationPrincipal AuthenticatedActor actor,
      @PathVariable UUID versionId) {
    return authoring.list(actor, versionId);
  }

  @GetMapping("/assessments/{id}/questions")
  public java.util.List<Map<String,Object>> questions(@AuthenticationPrincipal AuthenticatedActor actor,
      @PathVariable UUID id) {
    return authoring.questions(actor, id);
  }

  @GetMapping("/assessments/{id}/assignments")
  public java.util.List<Map<String,Object>> assignments(@AuthenticationPrincipal AuthenticatedActor actor,
      @PathVariable UUID id) {
    return authoring.assignments(actor, id);
  }

  @GetMapping("/enrollments/{enrollmentId}/available-assessments")
  public java.util.List<Map<String,Object>> available(@AuthenticationPrincipal AuthenticatedActor actor,
      @PathVariable UUID enrollmentId) {
    return attempts.available(actor, enrollmentId);
  }

  @GetMapping("/assessment-attempts/{attemptId}")
  public Map<String,Object> viewAttempt(@AuthenticationPrincipal AuthenticatedActor actor,
      @PathVariable UUID attemptId) {
    return attempts.view(actor, attemptId);
  }

  @GetMapping("/assessment-attempts/{attemptId}/result")
  public Map<String,Object> result(@AuthenticationPrincipal AuthenticatedActor actor,
      @PathVariable UUID attemptId) {
    return attempts.result(actor, attemptId);
  }

  @PutMapping("/assessments/{id}")
  public Map<String,Object> edit(@AuthenticationPrincipal AuthenticatedActor actor, @PathVariable UUID id,
      @RequestBody Map<String,Object> body) {
    authoring.edit(actor, id, body);
    return Map.of("updated", true);
  }

  @DeleteMapping("/assessments/{id}")
  public Map<String,Object> delete(@AuthenticationPrincipal AuthenticatedActor actor, @PathVariable UUID id) {
    authoring.delete(actor, id);
    return Map.of("deleted", true);
  }

  @DeleteMapping("/assessments/{id}/questions/{questionVersionId}")
  public Map<String,Object> detachQuestion(@AuthenticationPrincipal AuthenticatedActor actor, @PathVariable UUID id,
      @PathVariable UUID questionVersionId) {
    authoring.detachQuestion(actor, id, questionVersionId);
    return Map.of("detached", true);
  }

  @PostMapping("/assessments/{id}/questions")
  public Map<String, Object> addQuestion(@AuthenticationPrincipal AuthenticatedActor actor,
      @PathVariable UUID id, @RequestBody Map<String, Object> body) {
    authoring.addQuestion(actor, id, body);
    return Map.of("added", true);
  }

  @PostMapping("/assessments/{id}/assignments")
  public Map<String, Object> addAssignment(@AuthenticationPrincipal AuthenticatedActor actor,
      @PathVariable UUID id, @RequestBody Map<String, Object> body) {
    authoring.addAssignment(actor, id, body);
    return Map.of("added", true);
  }

  @PostMapping("/assessments/{id}/publish")
  public Map<String, Object> publish(@AuthenticationPrincipal AuthenticatedActor actor,
      @PathVariable UUID id) {
    authoring.publish(actor, id);
    return Map.of("status", "PUBLISHED");
  }

  @PostMapping("/assessments/{id}/enrollments/{enrollmentId}/attempts")
  @ResponseStatus(HttpStatus.CREATED)
  public Map<String, Object> start(@AuthenticationPrincipal AuthenticatedActor actor,
      @PathVariable UUID id, @PathVariable UUID enrollmentId) {
    return Map.of("attemptId", attempts.start(actor, id, enrollmentId));
  }

  @PostMapping("/assessment-attempts/{attemptId}/answers")
  public Map<String, Object> answer(@AuthenticationPrincipal AuthenticatedActor actor,
      @PathVariable UUID attemptId, @RequestBody Map<String, Object> body) {
    attempts.answer(actor, attemptId, body);
    return Map.of("saved", true);
  }

  @PostMapping("/assessment-attempts/{attemptId}/submit")
  public Map<String, Object> submit(@AuthenticationPrincipal AuthenticatedActor actor,
      @PathVariable UUID attemptId) {
    return Map.of("scorePercent", attempts.submit(actor, attemptId));
  }

  @PostMapping("/assessment-attempts/{attemptId}/assignments/{assignmentId}/submission")
  @ResponseStatus(HttpStatus.CREATED)
  public Map<String, Object> submitAssignment(@AuthenticationPrincipal AuthenticatedActor actor,
      @PathVariable UUID attemptId, @PathVariable UUID assignmentId,
      @RequestBody Map<String, Object> body) {
    return Map.of("submissionId", attempts.submitFinalAssignment(actor, attemptId, assignmentId, body));
  }
}

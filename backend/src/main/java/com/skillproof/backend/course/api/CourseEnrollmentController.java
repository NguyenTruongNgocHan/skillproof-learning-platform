package com.skillproof.backend.course.api;

import com.skillproof.backend.course.api.model.LessonProgressRequest;
import com.skillproof.backend.course.application.CourseEnrollmentService;
import com.skillproof.backend.identity.domain.AuthenticatedActor;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class CourseEnrollmentController {
  private final CourseEnrollmentService enrollments;
  public CourseEnrollmentController(CourseEnrollmentService enrollments) { this.enrollments = enrollments; }

  @PostMapping("/courses/{courseId}/versions/{versionId}/enroll")
  @ResponseStatus(HttpStatus.CREATED)
  public Map<String, Object> enroll(@AuthenticationPrincipal AuthenticatedActor actor,
      @PathVariable UUID courseId, @PathVariable UUID versionId) {
    return Map.of("enrollmentId", enrollments.enroll(actor, courseId, versionId));
  }

  @GetMapping("/me/enrollments")
  public List<Map<String, Object>> mine(@AuthenticationPrincipal AuthenticatedActor actor) {
    return enrollments.mine(actor);
  }

  @GetMapping("/courses/{courseId}/enrollments")
  public List<Map<String,Object>> roster(@AuthenticationPrincipal AuthenticatedActor actor,
      @PathVariable UUID courseId, @RequestParam(defaultValue = "50") int limit,
      @RequestParam(defaultValue = "0") int offset) {
    return enrollments.roster(actor, courseId, limit, offset);
  }

  @GetMapping("/me/enrollments/{enrollmentId}/learning-history")
  public Map<String,Object> learningHistory(@AuthenticationPrincipal AuthenticatedActor actor,@PathVariable UUID enrollmentId) {
    return enrollments.learningHistory(actor,enrollmentId);
  }

  @PutMapping("/enrollments/{enrollmentId}/lessons/{lessonId}/progress")
  public Map<String, Object> progress(@AuthenticationPrincipal AuthenticatedActor actor,
      @PathVariable UUID enrollmentId, @PathVariable UUID lessonId,
      @RequestBody LessonProgressRequest request) {
    enrollments.updateProgress(actor, enrollmentId, lessonId, request.status());
    return Map.of("updated", true);
  }

  @PostMapping("/enrollments/{enrollmentId}/evaluate-completion")
  public Map<String, Object> evaluate(@AuthenticationPrincipal AuthenticatedActor actor,
      @PathVariable UUID enrollmentId) {
    return enrollments.evaluateCompletion(actor, enrollmentId);
  }
}

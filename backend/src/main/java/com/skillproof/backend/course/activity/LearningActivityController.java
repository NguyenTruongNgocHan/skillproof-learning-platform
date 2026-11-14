package com.skillproof.backend.course.activity;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/courses/me/enrollments")
public class LearningActivityController {
  public record StartInput(
      @NotBlank String targetType, @NotNull UUID targetId, @NotNull UUID clientEventId) {}
  public record EventInput(@NotNull UUID clientEventId) {}

  private final LearningActivityService activities;

  public LearningActivityController(LearningActivityService activities) {
    this.activities = activities;
  }

  @PostMapping("/{enrollmentId}/learning-sessions")
  @ResponseStatus(HttpStatus.CREATED)
  public LearningActivityService.Session start(Authentication auth,
      @PathVariable UUID enrollmentId, @Valid @RequestBody StartInput input) {
    return activities.start((UUID) auth.getPrincipal(), enrollmentId,
        input.targetType(), input.targetId(), input.clientEventId());
  }

  @PostMapping("/learning-sessions/{sessionId}/heartbeat")
  public LearningActivityService.Session heartbeat(Authentication auth,
      @PathVariable UUID sessionId, @Valid @RequestBody EventInput input) {
    return activities.heartbeat((UUID) auth.getPrincipal(), sessionId, input.clientEventId());
  }

  @PostMapping("/learning-sessions/{sessionId}/pause")
  public LearningActivityService.Session pause(Authentication auth,
      @PathVariable UUID sessionId, @Valid @RequestBody EventInput input) {
    return activities.pause((UUID) auth.getPrincipal(), sessionId, input.clientEventId());
  }

  @PostMapping("/learning-sessions/{sessionId}/resume")
  public LearningActivityService.Session resume(Authentication auth,
      @PathVariable UUID sessionId, @Valid @RequestBody EventInput input) {
    return activities.resume((UUID) auth.getPrincipal(), sessionId, input.clientEventId());
  }

  @PostMapping("/learning-sessions/{sessionId}/complete")
  public LearningActivityService.Session complete(Authentication auth,
      @PathVariable UUID sessionId, @Valid @RequestBody EventInput input) {
    return activities.complete((UUID) auth.getPrincipal(), sessionId, input.clientEventId());
  }

  @PostMapping("/learning-sessions/{sessionId}/exit")
  public LearningActivityService.Session exit(Authentication auth,
      @PathVariable UUID sessionId, @Valid @RequestBody EventInput input) {
    return activities.exit((UUID) auth.getPrincipal(), sessionId, input.clientEventId());
  }
}

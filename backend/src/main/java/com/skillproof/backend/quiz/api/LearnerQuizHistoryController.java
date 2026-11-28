package com.skillproof.backend.quiz.api;

import com.skillproof.backend.identity.domain.AuthenticatedActor;
import com.skillproof.backend.quiz.application.QuizHistoryService;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Learner-facing read endpoints for immutable quiz and assessment attempts. */
@RestController
@RequestMapping("/api/v1/me/enrollments/{enrollmentId}")
public class LearnerQuizHistoryController {
  private final QuizHistoryService history;

  public LearnerQuizHistoryController(QuizHistoryService history) {
    this.history = history;
  }

  @GetMapping("/assessment-attempts")
  public List<Map<String,Object>> assessmentAttempts(@AuthenticationPrincipal AuthenticatedActor actor,
      @PathVariable UUID enrollmentId) {
    return history.assessmentAttempts(actor,enrollmentId);
  }

  @GetMapping("/lesson-quiz-attempts")
  public List<Map<String,Object>> lessonQuizAttempts(@AuthenticationPrincipal AuthenticatedActor actor,
      @PathVariable UUID enrollmentId) {
    return history.lessonQuizAttempts(actor,enrollmentId);
  }
}

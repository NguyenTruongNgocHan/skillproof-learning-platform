package com.skillproof.backend.quiz.api;

import com.skillproof.backend.identity.domain.AuthenticatedActor;
import com.skillproof.backend.quiz.application.LessonQuizAttemptService;
import com.skillproof.backend.quiz.application.LessonQuizAuthoringService;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** HTTP endpoints for course lesson quiz authoring and learner attempts. */
@RestController
@RequestMapping("/api/v1")
public class LessonQuizController {
  private final LessonQuizAuthoringService authoring;
  private final LessonQuizAttemptService attempts;

  public LessonQuizController(LessonQuizAuthoringService authoring, LessonQuizAttemptService attempts) {
    this.authoring = authoring;
    this.attempts = attempts;
  }

  @PostMapping("/course-lessons/{lessonId}/quiz")
  @ResponseStatus(HttpStatus.CREATED)
  public Map<String, Object> create(@AuthenticationPrincipal AuthenticatedActor actor,
      @PathVariable UUID lessonId, @RequestBody Map<String, Object> body) {
    return Map.of("id", authoring.create(actor, lessonId, body));
  }

  @PostMapping("/lesson-quizzes/{quizId}/questions")
  public Map<String, Object> addQuestion(@AuthenticationPrincipal AuthenticatedActor actor,
      @PathVariable UUID quizId, @RequestBody Map<String, Object> body) {
    authoring.addQuestion(actor, quizId, body);
    return Map.of("added", true);
  }

  @PutMapping("/lesson-quizzes/{quizId}")
  public Map<String,Object> update(@AuthenticationPrincipal AuthenticatedActor actor,@PathVariable UUID quizId,
      @RequestBody Map<String,Object> body) {
    authoring.update(actor,quizId,body);return Map.of("updated",true);
  }

  @DeleteMapping("/lesson-quizzes/{quizId}")
  public Map<String,Object> delete(@AuthenticationPrincipal AuthenticatedActor actor,@PathVariable UUID quizId) {
    authoring.delete(actor,quizId);return Map.of("deleted",true);
  }

  @DeleteMapping("/lesson-quizzes/{quizId}/questions/{questionVersionId}")
  public Map<String,Object> removeQuestion(@AuthenticationPrincipal AuthenticatedActor actor,@PathVariable UUID quizId,
      @PathVariable UUID questionVersionId) {
    authoring.removeQuestion(actor,quizId,questionVersionId);return Map.of("deleted",true);
  }

  @PostMapping("/lesson-quizzes/{quizId}/enrollments/{enrollmentId}/attempts")
  @ResponseStatus(HttpStatus.CREATED)
  public Map<String, Object> start(@AuthenticationPrincipal AuthenticatedActor actor,
      @PathVariable UUID quizId, @PathVariable UUID enrollmentId) {
    return Map.of("attemptId", attempts.start(actor, quizId, enrollmentId));
  }

  @PostMapping("/lesson-quiz-attempts/{attemptId}/answers")
  public Map<String, Object> answer(@AuthenticationPrincipal AuthenticatedActor actor,
      @PathVariable UUID attemptId, @RequestBody Map<String, Object> body) {
    attempts.answer(actor, attemptId, body);
    return Map.of("saved", true);
  }

  @PostMapping("/lesson-quiz-attempts/{attemptId}/submit")
  public Map<String, Object> submit(@AuthenticationPrincipal AuthenticatedActor actor,
      @PathVariable UUID attemptId) {
    return Map.of("scorePercent", attempts.submit(actor, attemptId));
  }
}

package com.skillproof.backend.question.api;

import com.skillproof.backend.identity.domain.AuthenticatedActor;
import com.skillproof.backend.question.application.QuestionService;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** HTTP contract for the shared, versioned question pool and its review queues. */
@RestController
@RequestMapping("/api/v1")
public class QuestionController {
  private final QuestionService questions;

  public QuestionController(QuestionService questions) {
    this.questions = questions;
  }

  @PostMapping("/question-contributions")
  @ResponseStatus(HttpStatus.CREATED)
  public Map<String, Object> contribute(@AuthenticationPrincipal AuthenticatedActor actor,
      @RequestBody Map<String, Object> body) {
    return Map.of("contributionId", questions.contribute(actor, body), "status", "PENDING");
  }

  @GetMapping("/me/question-contributions")
  public List<Map<String, Object>> mine(@AuthenticationPrincipal AuthenticatedActor actor) {
    return questions.mine(actor);
  }

  @GetMapping("/question-contributions/{id}")
  public Map<String, Object> contribution(@AuthenticationPrincipal AuthenticatedActor actor,
      @PathVariable UUID id) {
    return questions.detail(actor, id);
  }

  @GetMapping("/admin/question-contributions")
  public List<Map<String, Object>> queue(@AuthenticationPrincipal AuthenticatedActor actor) {
    return questions.queue(actor);
  }

  @PostMapping("/admin/question-contributions/{id}/decision")
  public Map<String, Object> review(@AuthenticationPrincipal AuthenticatedActor actor,
      @PathVariable UUID id, @RequestBody Map<String, Object> body) {
    return Map.of("contributionId", questions.review(actor, id, body), "decided", true);
  }

  @PostMapping("/admin/question-duplicate-candidates/{candidateId}/decision")
  public Map<String, Object> decideDuplicate(@AuthenticationPrincipal AuthenticatedActor actor,
      @PathVariable UUID candidateId, @RequestBody Map<String, Object> body) {
    questions.decideDuplicate(actor, candidateId, body);
    return Map.of("candidateId", candidateId, "decided", true);
  }

  @GetMapping("/questions")
  public List<Map<String, Object>> search(@AuthenticationPrincipal AuthenticatedActor actor,
      @RequestParam(required = false) String q,
      @RequestParam(required = false) String difficulty,
      @RequestParam(defaultValue = "50") int limit) {
    return questions.search(actor, q, difficulty, limit);
  }

  @GetMapping("/questions/{id}")
  public Map<String, Object> currentQuestion(@AuthenticationPrincipal AuthenticatedActor actor,
      @PathVariable UUID id) {
    return questions.latestQuestionDetail(actor, id);
  }

  @GetMapping("/question-versions/{id}")
  public Map<String, Object> version(@AuthenticationPrincipal AuthenticatedActor actor,
      @PathVariable UUID id) {
    return questions.questionDetail(actor, id);
  }

  @GetMapping("/questions/{questionId}/versions")
  public List<Map<String, Object>> versions(@AuthenticationPrincipal AuthenticatedActor actor,
      @PathVariable UUID questionId) {
    return questions.versions(actor, questionId);
  }

  @PostMapping("/questions/{questionId}/revisions")
  @ResponseStatus(HttpStatus.CREATED)
  public Map<String, Object> revise(@AuthenticationPrincipal AuthenticatedActor actor,
      @PathVariable UUID questionId, @RequestBody Map<String, Object> body) {
    return Map.of("contributionId", questions.submitRevision(actor, questionId, body), "status", "PENDING");
  }

  @GetMapping("/question-versions/{id}/options")
  public List<Map<String, Object>> options(@PathVariable UUID id) {
    return questions.options(id);
  }
}

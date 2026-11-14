package com.skillproof.backend.quiz.api;

import com.skillproof.backend.quiz.application.QuestionContributionService;
import com.skillproof.backend.quiz.application.QuestionContributionService.Review;
import com.skillproof.backend.quiz.application.QuestionContributionService.ReviewDetail;
import com.skillproof.backend.quiz.application.QuestionContributionService.Status;
import com.skillproof.backend.quiz.application.QuestionContributionService.Submission;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
public class QuestionContributionController {
  private final QuestionContributionService contributions;

  public QuestionContributionController(QuestionContributionService contributions) {
    this.contributions = contributions;
  }

  @PostMapping("/question-contributions")
  @ResponseStatus(HttpStatus.CREATED)
  public Map<String, Object> submit(Authentication auth, @RequestBody Submission input) {
    return contributions.submit((UUID) auth.getPrincipal(), input);
  }

  @GetMapping("/me/question-contributions")
  public List<Map<String, Object>> mine(Authentication auth,
      @RequestParam(defaultValue = "0") int page) {
    return contributions.mine((UUID) auth.getPrincipal(), page);
  }

  @GetMapping("/admin/question-contributions")
  public List<Map<String, Object>> queue(Authentication auth,
      @RequestParam(defaultValue = "PENDING") Status status,
      @RequestParam(required = false) UUID skill,
      @RequestParam(required = false) Integer difficulty,
      @RequestParam(defaultValue = "0") int page) {
    return contributions.queue((UUID) auth.getPrincipal(), status, skill, difficulty, page);
  }

  @GetMapping("/admin/question-contributions/{id}")
  public ReviewDetail detail(Authentication auth, @PathVariable UUID id) {
    return contributions.detail((UUID) auth.getPrincipal(), id);
  }

  @PostMapping("/admin/question-contributions/{id}/decision")
  public Map<String, Object> decide(Authentication auth, @PathVariable UUID id,
      @RequestBody Review review) {
    return contributions.decide((UUID) auth.getPrincipal(), id, review);
  }
}

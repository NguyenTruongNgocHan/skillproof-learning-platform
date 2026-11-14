package com.skillproof.backend.quiz.api;

import com.skillproof.backend.quiz.application.AdminQuestionReviewService;
import java.util.*;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/admin/question-revisions")
public class AdminQuestionReviewController {
  private final AdminQuestionReviewService s;

  public AdminQuestionReviewController(AdminQuestionReviewService s) {
    this.s = s;
  }

  @GetMapping("/{id}/review")
  public Map<String, Object> review(
      Authentication a, @PathVariable UUID id, @RequestParam String reason) {
    return s.review((UUID) a.getPrincipal(), id, reason);
  }
}

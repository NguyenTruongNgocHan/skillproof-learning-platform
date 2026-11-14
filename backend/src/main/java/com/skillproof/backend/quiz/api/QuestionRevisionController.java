package com.skillproof.backend.quiz.api;

import com.skillproof.backend.quiz.application.*;
import java.util.*;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/question-revisions")
public class QuestionRevisionController {
  private final QuestionRevisionService s;

  public QuestionRevisionController(QuestionRevisionService s) {
    this.s = s;
  }

  public record Draft(
      UUID bankId,
      UUID questionId,
      UUID baseRevisionId,
      String stem,
      List<QuizAuthoringService.Option> options,
      QuestionRevisionService.Metadata metadata) {}

  public record Update(long expectedVersion, QuestionRevisionService.Metadata metadata) {}

  public record Release(long expectedVersion) {}

  public record Attachment(UUID mediaId, UUID optionId, String purpose, String altText) {}

  @PostMapping
  public UUID draft(Authentication a, @RequestBody Draft d) {
    return s.draft(
        (UUID) a.getPrincipal(),
        d.bankId(),
        d.questionId(),
        d.baseRevisionId(),
        d.stem(),
        d.options(),
        d.metadata());
  }

  @DeleteMapping("/{id}/attachments/{attachment}")
  public void detach(Authentication a, @PathVariable UUID id, @PathVariable UUID attachment) {
    s.detach((UUID) a.getPrincipal(), id, attachment);
  }

  @GetMapping("/{id}")
  public Map<String, Object> get(Authentication a, @PathVariable UUID id) {
    return s.detail((UUID) a.getPrincipal(), id);
  }

  @PutMapping("/{id}/metadata")
  public void update(Authentication a, @PathVariable UUID id, @RequestBody Update u) {
    s.update((UUID) a.getPrincipal(), id, u.expectedVersion(), u.metadata());
  }

  @PostMapping("/{id}/release")
  public void release(Authentication a, @PathVariable UUID id, @RequestBody Release r) {
    s.release((UUID) a.getPrincipal(), id, r.expectedVersion());
  }

  @PostMapping("/{id}/attachments")
  public void attach(Authentication a, @PathVariable UUID id, @RequestBody Attachment r) {
    s.attach((UUID) a.getPrincipal(), id, r.mediaId(), r.optionId(), r.purpose(), r.altText());
  }
}

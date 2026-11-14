package com.skillproof.backend.quiz.api;

import com.skillproof.backend.quiz.application.QuestionBankDirectoryService;
import java.util.*;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/workspace")
public class QuestionBankDirectoryController {
  private final QuestionBankDirectoryService s;

  public QuestionBankDirectoryController(QuestionBankDirectoryService s) {
    this.s = s;
  }

  @GetMapping("/organizations/{org}/question-banks")
  public List<Map<String, Object>> list(Authentication a, @PathVariable UUID org) {
    return s.banks((UUID) a.getPrincipal(), org);
  }

  public record Metadata(String description) {}

  @PutMapping("/question-banks/{id}/metadata")
  public void metadata(Authentication a, @PathVariable UUID id, @RequestBody Metadata m) {
    s.description((UUID) a.getPrincipal(), id, m.description());
  }

  @GetMapping("/question-banks/{id}")
  public Map<String, Object> detail(Authentication a, @PathVariable UUID id) {
    return s.detail((UUID) a.getPrincipal(), id);
  }
}

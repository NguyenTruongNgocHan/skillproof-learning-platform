package com.skillproof.backend.battle.api;

import com.skillproof.backend.battle.application.BattleService;
import com.skillproof.backend.identity.domain.AuthenticatedActor;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Learner-facing battle queue, readiness, state and answer API. */
@RestController
@RequestMapping("/api/v1/battles")
public class BattleController {
  private final BattleService battles;

  public BattleController(BattleService battles) {
    this.battles = battles;
  }

  @PostMapping("/queue")
  @ResponseStatus(HttpStatus.CREATED)
  public Map<String, Object> queue(@AuthenticationPrincipal AuthenticatedActor actor,
      @RequestBody Map<String, Object> body) {
    return battles.enqueue(actor, body);
  }

  @GetMapping("/queue/{id}")
  public Map<String, Object> queueState(@AuthenticationPrincipal AuthenticatedActor actor,
      @PathVariable UUID id) {
    return battles.queueEntry(actor, id);
  }

  @DeleteMapping("/queue/{id}")
  public Map<String, Object> cancel(@AuthenticationPrincipal AuthenticatedActor actor,
      @PathVariable UUID id) {
    battles.cancel(actor, id);
    return Map.of("cancelled", true);
  }

  @GetMapping("/queue/me/active")
  public List<Map<String, Object>> activeQueue(@AuthenticationPrincipal AuthenticatedActor actor) {
    return battles.activeQueue(actor);
  }

  @GetMapping("/me/active")
  public List<Map<String, Object>> active(@AuthenticationPrincipal AuthenticatedActor actor) {
    return battles.activeBattles(actor);
  }

  @GetMapping("/{id}")
  public Map<String, Object> state(@AuthenticationPrincipal AuthenticatedActor actor,
      @PathVariable UUID id) {
    return battles.state(actor, id);
  }

  @PostMapping("/{id}/ready")
  public Map<String, Object> ready(@AuthenticationPrincipal AuthenticatedActor actor,
      @PathVariable UUID id) {
    return battles.ready(actor, id);
  }

  @PostMapping("/{id}/questions/{questionId}/answers")
  public Map<String, Object> answer(@AuthenticationPrincipal AuthenticatedActor actor,
      @PathVariable UUID id, @PathVariable UUID questionId,
      @RequestBody Map<String, Object> body) {
    battles.answer(actor, id, questionId, body);
    return Map.of("submitted", true);
  }

  @PostMapping("/{id}/finish")
  public Map<String, Object> finish(@AuthenticationPrincipal AuthenticatedActor actor,
      @PathVariable UUID id) {
    return battles.finish(actor, id);
  }
}

package com.skillproof.backend.discovery.api;

import com.skillproof.backend.discovery.application.LearningGoalService;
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
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/me/learning-goals")
public class LearningGoalController {
  private final LearningGoalService goals;
  public LearningGoalController(LearningGoalService goals){this.goals=goals;}
  @GetMapping public List<Map<String,Object>> list(@AuthenticationPrincipal AuthenticatedActor actor){return goals.list(actor);}
  @PostMapping @ResponseStatus(HttpStatus.CREATED)
  public Map<String,Object> create(@AuthenticationPrincipal AuthenticatedActor actor,@RequestBody Map<String,Object> body){return Map.of("goalId",goals.create(actor,body));}
  @PutMapping("/{goalId}")
  public Map<String,Object> update(@AuthenticationPrincipal AuthenticatedActor actor,@PathVariable UUID goalId,@RequestBody Map<String,Object> body){goals.update(actor,goalId,body);return Map.of("updated",true);}
  @DeleteMapping("/{goalId}") @ResponseStatus(HttpStatus.NO_CONTENT)
  public void archive(@AuthenticationPrincipal AuthenticatedActor actor,@PathVariable UUID goalId){goals.archive(actor,goalId);}
}

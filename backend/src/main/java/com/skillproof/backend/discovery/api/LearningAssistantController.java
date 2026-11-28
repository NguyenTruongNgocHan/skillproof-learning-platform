package com.skillproof.backend.discovery.api;

import com.skillproof.backend.discovery.application.LearningAssistantService;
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

@RestController
@RequestMapping("/api/v1/me/assistant/conversations")
public class LearningAssistantController {
  private final LearningAssistantService assistant;
  public LearningAssistantController(LearningAssistantService assistant){this.assistant=assistant;}

  @GetMapping public List<Map<String,Object>> conversations(@AuthenticationPrincipal AuthenticatedActor actor){return assistant.conversations(actor);}
  @PostMapping @ResponseStatus(HttpStatus.CREATED)
  public Map<String,Object> create(@AuthenticationPrincipal AuthenticatedActor actor,@RequestBody Map<String,Object> body){return Map.of("conversationId",assistant.createConversation(actor,body));}
  @GetMapping("/{conversationId}/messages")
  public List<Map<String,Object>> messages(@AuthenticationPrincipal AuthenticatedActor actor,@PathVariable UUID conversationId){return assistant.messages(actor,conversationId);}
  @PostMapping("/{conversationId}/messages")
  public Map<String,Object> send(@AuthenticationPrincipal AuthenticatedActor actor,@PathVariable UUID conversationId,@RequestBody Map<String,Object> body){return assistant.send(actor,conversationId,body);}
  @DeleteMapping("/{conversationId}") @ResponseStatus(HttpStatus.NO_CONTENT)
  public void archive(@AuthenticationPrincipal AuthenticatedActor actor,@PathVariable UUID conversationId){assistant.archive(actor,conversationId);}
}

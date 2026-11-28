package com.skillproof.backend.discovery.api;

import com.skillproof.backend.discovery.application.LearningActivityService;
import com.skillproof.backend.identity.domain.AuthenticatedActor;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController @RequestMapping("/api/v1")
public class LearningActivityController {
  private final LearningActivityService service;
  public LearningActivityController(LearningActivityService service){this.service=service;}
  @GetMapping("/me/learning-activity/sessions") public java.util.List<Map<String,Object>> history(@AuthenticationPrincipal AuthenticatedActor actor){return service.history(actor);}
  @PostMapping("/learning-activity/sessions") @ResponseStatus(HttpStatus.CREATED)
  public Map<String,Object> start(@AuthenticationPrincipal AuthenticatedActor actor,@RequestBody Map<String,Object> body){return Map.of("sessionId",service.start(actor,uuid(body,"enrollmentId"),text(body,"targetType"),uuid(body,"targetId"),uuid(body,"clientEventId")));}
  @PostMapping("/learning-activity/sessions/{id}/heartbeat")
  public Map<String,Object> heartbeat(@AuthenticationPrincipal AuthenticatedActor actor,@PathVariable UUID id,@RequestBody Map<String,Object> body){return Map.of("creditedSeconds",service.heartbeat(actor,id,uuid(body,"clientEventId")));}
  @PostMapping("/learning-activity/sessions/{id}/transition")
  public Map<String,Object> transition(@AuthenticationPrincipal AuthenticatedActor actor,@PathVariable UUID id,@RequestBody Map<String,Object> body){service.transition(actor,id,uuid(body,"clientEventId"),text(body,"action"));return Map.of("updated",true);}
  private String text(Map<String,Object>b,String key){Object v=b.get(key);if(v==null||String.valueOf(v).isBlank())throw com.skillproof.backend.common.domain.BusinessException.badRequest("INVALID_"+key.toUpperCase(),key+" is required");return String.valueOf(v);}
  private UUID uuid(Map<String,Object>b,String key){try{return UUID.fromString(text(b,key));}catch(IllegalArgumentException e){throw com.skillproof.backend.common.domain.BusinessException.badRequest("INVALID_"+key.toUpperCase(),key+" must be a UUID");}}
}

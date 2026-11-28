package com.skillproof.backend.discovery.api;

import com.skillproof.backend.discovery.application.DiscoveryService;
import com.skillproof.backend.identity.domain.AuthenticatedActor;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController @RequestMapping("/api/v1/discovery")
public class DiscoveryController {
  private final DiscoveryService service;
  public DiscoveryController(DiscoveryService service){this.service=service;}
  @GetMapping("/recommendations") public Map<String,Object> recommendations(@AuthenticationPrincipal AuthenticatedActor actor,@RequestParam(defaultValue="10") int limit,@RequestParam(required=false) String query){return service.recommendations(actor,limit,query);}
  @PostMapping("/interactions") @ResponseStatus(HttpStatus.CREATED)
  public Map<String,Object> interaction(@AuthenticationPrincipal AuthenticatedActor actor,@RequestBody Map<String,Object> body){return Map.of("interactionId",service.interaction(actor,body));}
}

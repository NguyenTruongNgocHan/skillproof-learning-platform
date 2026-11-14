package com.skillproof.backend.blockchain.api;

import com.skillproof.backend.blockchain.application.ProofOperationsService;
import java.util.*;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/admin/proof-jobs")
public class ProofOperationsController {
  private final ProofOperationsService service;

  public ProofOperationsController(ProofOperationsService service) {
    this.service = service;
  }

  @GetMapping
  public List<Map<String, Object>> list(Authentication actor) {
    return service.list((UUID) actor.getPrincipal());
  }

  @PostMapping("/{id}/retry")
  public void retry(Authentication actor, @PathVariable UUID id) {
    service.retry((UUID) actor.getPrincipal(), id);
  }
}

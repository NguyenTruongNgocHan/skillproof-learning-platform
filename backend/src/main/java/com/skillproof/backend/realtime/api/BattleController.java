package com.skillproof.backend.realtime.api;

import com.skillproof.backend.realtime.contract.RealtimeTransport;
import com.skillproof.backend.realtime.application.BattleService;
import java.util.*;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/realtime")
public class BattleController {
  private final BattleService s;

  public BattleController(BattleService s) {
    this.s = s;
  }

  @PostMapping("/ticket")
  public Map<String, Object> ticket(Authentication a) {
    return Map.of(
        "ticket",
        s.ticket((UUID) a.getPrincipal(), (UUID) a.getDetails()),
        "expiresIn",
        RealtimeTransport.TICKET_TTL_SECONDS,
        "path",
        RealtimeTransport.PATH);
  }

  @GetMapping("/active")
  public List<Map<String, Object>> active(Authentication a) {
    return s.active((UUID) a.getPrincipal());
  }

  @GetMapping("/battles/{id}")
  public Map<String, Object> snapshot(Authentication a, @PathVariable UUID id) {
    return s.snapshot((UUID) a.getPrincipal(), id);
  }
}

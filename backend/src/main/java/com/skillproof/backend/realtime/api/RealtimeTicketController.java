package com.skillproof.backend.realtime.api;

import com.skillproof.backend.identity.domain.AuthenticatedActor;
import com.skillproof.backend.realtime.application.RealtimeTicketService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Keeps bearer tokens out of browser WebSocket URLs. */
@RestController
@RequestMapping("/api/v1/realtime")
public class RealtimeTicketController {
  private final RealtimeTicketService tickets;

  public RealtimeTicketController(RealtimeTicketService tickets) {
    this.tickets = tickets;
  }

  @PostMapping("/ticket")
  public TicketResponse ticket(@AuthenticationPrincipal AuthenticatedActor actor) {
    return new TicketResponse(tickets.issue(actor), tickets.ttlSeconds(), "/ws/realtime");
  }

  public record TicketResponse(String ticket, long expiresIn, String path) {}
}

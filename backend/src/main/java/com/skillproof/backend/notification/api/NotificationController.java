package com.skillproof.backend.notification.api;

import com.skillproof.backend.identity.domain.AuthenticatedActor;
import com.skillproof.backend.notification.application.NotificationQueryService;
import java.util.Map;
import java.util.UUID;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/notifications")
public class NotificationController {
  private final NotificationQueryService queries;
  public NotificationController(NotificationQueryService queries) { this.queries = queries; }
  @GetMapping
  public Map<String, Object> list(
      @AuthenticationPrincipal AuthenticatedActor actor,
      @RequestParam(defaultValue = "20") int limit,
      @RequestParam(defaultValue = "0") int offset) {
    return queries.page(actor.userId(), limit, offset);
  }
  @PostMapping("/{id}/read")
  public Map<String, Object> read(
      @AuthenticationPrincipal AuthenticatedActor actor, @PathVariable UUID id) {
    queries.markRead(id, actor.userId());
    return Map.of("id", id, "read", true);
  }
}

package com.skillproof.backend.discovery.api;

import com.skillproof.backend.discovery.application.TalentDirectoryService;
import com.skillproof.backend.identity.domain.AuthenticatedActor;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/discovery/talent")
public class TalentDirectoryController {
  private final TalentDirectoryService directory;
  public TalentDirectoryController(TalentDirectoryService directory) { this.directory = directory; }

  @GetMapping
  public List<Map<String, Object>> search(@AuthenticationPrincipal AuthenticatedActor actor,
      @RequestParam(required = false) String q, @RequestParam(required = false) UUID skillId,
      @RequestParam(defaultValue = "30") int limit, @RequestParam(defaultValue = "0") int offset) {
    return directory.search(actor, q, skillId, limit, offset);
  }
  @GetMapping("/{userId}")
  public Map<String, Object> profile(@AuthenticationPrincipal AuthenticatedActor actor, @PathVariable UUID userId) {
    return directory.profile(actor, userId);
  }
}

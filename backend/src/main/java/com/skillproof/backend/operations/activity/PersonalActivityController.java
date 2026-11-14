package com.skillproof.backend.operations.activity;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/me/activity")
public class PersonalActivityController {
  private static final int PAGE_SIZE = 50;
  private final JdbcTemplate jdbc;

  public PersonalActivityController(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  @GetMapping
  public List<Map<String, Object>> history(
      Authentication authentication, @RequestParam(defaultValue = "0") int page) {
    int safePage = Math.max(0, Math.min(page, 100_000));
    UUID actor = (UUID) authentication.getPrincipal();
    return jdbc.queryForList("""
        SELECT id, actor_role, event_type, http_method, route, outcome, http_status, occurred_at
        FROM personal_activity_event
        WHERE actor_id = ?
        ORDER BY occurred_at DESC, id DESC
        LIMIT ? OFFSET ?
        """, actor, PAGE_SIZE, (long) safePage * PAGE_SIZE);
  }
}

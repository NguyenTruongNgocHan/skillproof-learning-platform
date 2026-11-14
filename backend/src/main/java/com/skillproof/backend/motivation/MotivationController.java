package com.skillproof.backend.motivation;

import java.util.List;
import java.util.UUID;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/motivation")
public class MotivationController {
  private final MotivationService motivation;

  public MotivationController(MotivationService motivation) {
    this.motivation = motivation;
  }

  @GetMapping("/leaderboard")
  public MotivationService.Leaderboard leaderboard(
      @RequestParam(required = false) String month,
      @RequestParam(defaultValue = "0") int page) {
    return motivation.leaderboard(month, page);
  }

  @GetMapping("/me/events")
  public List<MotivationService.Entry> history(
      Authentication authentication, @RequestParam(defaultValue = "0") int page) {
    return motivation.history((UUID) authentication.getPrincipal(), page);
  }
}

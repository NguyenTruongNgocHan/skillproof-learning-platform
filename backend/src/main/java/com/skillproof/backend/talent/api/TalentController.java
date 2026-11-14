package com.skillproof.backend.talent.api;

import com.skillproof.backend.motivation.MotivationService;
import com.skillproof.backend.talent.application.TalentService;
import java.util.*;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
public class TalentController {
  private final TalentService s;

  private final MotivationService motivation;

  public TalentController(TalentService s, MotivationService motivation) {
    this.motivation = motivation;
    this.s = s;
  }

  public record Privacy(
      String visibility,
      boolean leaderboard,
      boolean contactable,
      boolean shareLearning,
      boolean shareCertificates,
      boolean shareBattle,
      boolean shareActivity,
      boolean shareCommunity) {}

  public record Invitation(UUID learnerId, String message) {}

  public record Decision(boolean accept) {}

  @PutMapping("/me/visibility")
  public void privacy(Authentication a, @RequestBody Privacy p) {
    s.privacy(
        (UUID) a.getPrincipal(),
        p.visibility(),
        p.leaderboard(),
        p.contactable(),
        p.shareLearning(),
        p.shareCertificates(),
        p.shareBattle(),
        p.shareActivity(),
        p.shareCommunity());
  }

  @GetMapping("/organizations/{org}/talent")
  public List<Map<String, Object>> discover(
      Authentication a, @PathVariable UUID org, @RequestParam(defaultValue = "0") int page) {
    return s.discover((UUID) a.getPrincipal(), org, page);
  }

  @GetMapping("/learners/{learner}/portfolio")
  public Map<String, Object> portfolio(
      Authentication a,
      @PathVariable UUID learner,
      @RequestParam(required = false) UUID organizationId) {
    return s.portfolio((UUID) a.getPrincipal(), organizationId, learner);
  }

  @PostMapping("/organizations/{org}/connections")
  public UUID invite(Authentication a, @PathVariable UUID org, @RequestBody Invitation i) {
    return s.invite((UUID) a.getPrincipal(), org, i.learnerId(), i.message());
  }

  @DeleteMapping("/connections/{id}/consent")
  public void revoke(Authentication a, @PathVariable UUID id) {
    s.revokeConsent((UUID) a.getPrincipal(), id);
  }

  @GetMapping("/public/learners/{id}/portfolio")
  public Map<String, Object> publicPortfolio(@PathVariable UUID id) {
    return s.portfolio(null, null, id);
  }

  @GetMapping("/me/connections")
  public List<Map<String, Object>> inbox(Authentication a) {
    return s.inbox((UUID) a.getPrincipal());
  }

  @PostMapping("/connections/{id}/decision")
  public void decide(Authentication a, @PathVariable UUID id, @RequestBody Decision d) {
    s.decide((UUID) a.getPrincipal(), id, d.accept());
  }

  @GetMapping("/connections/{id}/contact")
  public Map<String, Object> contact(Authentication a, @PathVariable UUID id) {
    return s.contact((UUID) a.getPrincipal(), id);
  }

  @PostMapping("/me/blocked-organizations/{org}")
  public void block(Authentication a, @PathVariable UUID org) {
    s.block((UUID) a.getPrincipal(), org);
  }

  @GetMapping(value = "/leaderboard", params = {"skill", "season"})
  public List<Map<String, Object>> leaderboard(
      @RequestParam UUID skill,
      @RequestParam String season,
      @RequestParam(defaultValue = "0") int page) {
    return s.leaderboard(skill, season, page);
  }
  @GetMapping(value = "/leaderboard", params = {"!skill", "!season"})
  public List<MotivationService.Standing> motivationLeaderboard(
      @RequestParam(defaultValue = "0") int page) {
    return motivation.leaderboard(null, page).entries();
  }
}

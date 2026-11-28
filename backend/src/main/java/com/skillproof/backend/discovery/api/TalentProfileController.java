package com.skillproof.backend.discovery.api;

import com.skillproof.backend.discovery.application.TalentProfileService;
import com.skillproof.backend.identity.domain.AuthenticatedActor;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/me/talent-profile")
public class TalentProfileController {
  private final TalentProfileService profiles;
  public TalentProfileController(TalentProfileService profiles) { this.profiles = profiles; }

  @GetMapping public Map<String, Object> me(@AuthenticationPrincipal AuthenticatedActor actor) { return profiles.me(actor); }
  @PutMapping public Map<String, Object> update(@AuthenticationPrincipal AuthenticatedActor actor, @RequestBody Map<String, Object> body) { return profiles.update(actor, body); }
  @PutMapping("/skills") public Map<String, Object> skills(@AuthenticationPrincipal AuthenticatedActor actor, @RequestBody Map<String, Object> body) {
    profiles.replaceSkills(actor, body.get("skills")); return Map.of("skills", profiles.skills(actor));
  }
  @GetMapping("/skills") public List<Map<String, Object>> ownSkills(@AuthenticationPrincipal AuthenticatedActor actor) { return profiles.skills(actor); }
  @PostMapping("/experience") @ResponseStatus(HttpStatus.CREATED)
  public Map<String, Object> addExperience(@AuthenticationPrincipal AuthenticatedActor actor, @RequestBody Map<String, Object> body) { return Map.of("id", profiles.addExperience(actor, body)); }
  @GetMapping("/experience") public List<Map<String, Object>> experience(@AuthenticationPrincipal AuthenticatedActor actor) { return profiles.experiences(actor); }
  @DeleteMapping("/experience/{id}") public Map<String, Object> deleteExperience(@AuthenticationPrincipal AuthenticatedActor actor, @PathVariable UUID id) {
    profiles.deleteExperience(actor, id); return Map.of("deleted", true);
  }
  @PostMapping("/education") @ResponseStatus(HttpStatus.CREATED)
  public Map<String, Object> addEducation(@AuthenticationPrincipal AuthenticatedActor actor, @RequestBody Map<String, Object> body) { return Map.of("id", profiles.addEducation(actor, body)); }
  @GetMapping("/education") public List<Map<String, Object>> education(@AuthenticationPrincipal AuthenticatedActor actor) { return profiles.education(actor); }
  @DeleteMapping("/education/{id}") public Map<String, Object> deleteEducation(@AuthenticationPrincipal AuthenticatedActor actor, @PathVariable UUID id) {
    profiles.deleteEducation(actor, id); return Map.of("deleted", true);
  }
}

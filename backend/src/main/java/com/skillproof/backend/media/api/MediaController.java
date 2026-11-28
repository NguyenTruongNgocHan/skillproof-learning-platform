package com.skillproof.backend.media.api;

import com.skillproof.backend.common.application.RequestValues;
import com.skillproof.backend.identity.domain.AuthenticatedActor;
import com.skillproof.backend.media.application.MediaService;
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
@RequestMapping("/api/v1/media")
public class MediaController {
  private final MediaService service;

  public MediaController(MediaService service) { this.service = service; }

  @PostMapping("/upload-tickets")
  @ResponseStatus(HttpStatus.CREATED)
  public Map<String,Object> issue(@AuthenticationPrincipal AuthenticatedActor actor, @RequestBody Map<String,Object> body) {
    return service.issue(actor, body);
  }

  @PostMapping("/upload-tickets/{id}/complete")
  @ResponseStatus(HttpStatus.CREATED)
  public Map<String,Object> complete(@AuthenticationPrincipal AuthenticatedActor actor, @PathVariable UUID id, @RequestBody Map<String,Object> body) {
    return Map.of("mediaAssetId", service.complete(actor, id, body));
  }

  @GetMapping("/assets")
  public List<Map<String,Object>> listMine(@AuthenticationPrincipal AuthenticatedActor actor) {
    return service.listMine(actor);
  }

  @GetMapping("/assets/{id}/download-url")
  public Map<String,Object> download(@AuthenticationPrincipal AuthenticatedActor actor, @PathVariable UUID id) {
    return Map.of("url", service.download(actor, id), "expiresInSeconds", 600);
  }

  @DeleteMapping("/assets/{id}")
  @ResponseStatus(HttpStatus.ACCEPTED)
  public Map<String,Object> remove(@AuthenticationPrincipal AuthenticatedActor actor, @PathVariable UUID id) {
    service.remove(actor, id);
    return Map.of("scheduled", true);
  }

  @PutMapping("/assets/{id}/visibility")
  public Map<String,Object> visibility(@AuthenticationPrincipal AuthenticatedActor actor, @PathVariable UUID id, @RequestBody Map<String,Object> body) {
    service.visibility(actor, id, body);
    return Map.of("updated", true);
  }

  @PutMapping("/me/avatar")
  public Map<String,Object> avatar(@AuthenticationPrincipal AuthenticatedActor actor, @RequestBody Map<String,Object> body) {
    service.avatar(actor, RequestValues.uuid(body, "mediaAssetId", true));
    return Map.of("updated", true);
  }

  @PutMapping("/organizations/{orgId}/brand")
  public Map<String,Object> brand(@AuthenticationPrincipal AuthenticatedActor actor, @PathVariable UUID orgId, @RequestBody Map<String,Object> body) {
    service.brand(actor, orgId, body);
    return Map.of("updated", true);
  }

  @PostMapping("/organizations/{orgId}/evidence")
  public Map<String,Object> evidence(@AuthenticationPrincipal AuthenticatedActor actor, @PathVariable UUID orgId, @RequestBody Map<String,Object> body) {
    service.organizationEvidence(actor, orgId, body);
    return Map.of("added", true);
  }

  @PutMapping("/course-versions/{versionId}/cover")
  public Map<String,Object> courseCover(@AuthenticationPrincipal AuthenticatedActor actor, @PathVariable UUID versionId, @RequestBody Map<String,Object> body) {
    service.courseCover(actor, versionId, body);
    return Map.of("updated", true);
  }

  @PostMapping("/admin/assets/{id}/cleanup")
  public Map<String,Object> cleanup(@AuthenticationPrincipal AuthenticatedActor actor, @PathVariable UUID id) {
    service.cleanup(actor, id);
    return Map.of("scheduled", true);
  }
}

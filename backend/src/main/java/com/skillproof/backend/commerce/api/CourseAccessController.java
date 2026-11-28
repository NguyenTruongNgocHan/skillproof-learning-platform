package com.skillproof.backend.commerce.api;

import com.skillproof.backend.commerce.application.CourseAccessService;
import com.skillproof.backend.common.application.RequestValues;
import com.skillproof.backend.identity.domain.AuthenticatedActor;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class CourseAccessController {
  private final CourseAccessService access;
  public CourseAccessController(CourseAccessService access) { this.access = access; }

  @PostMapping("/course-versions/{versionId}/access-requests")
  public Map<String, Object> request(@AuthenticationPrincipal AuthenticatedActor actor, @PathVariable UUID versionId) {
    return Map.of("requestId", access.requestAccess(actor, versionId));
  }
  @GetMapping("/course-versions/{versionId}/access-requests")
  public List<Map<String, Object>> queue(@AuthenticationPrincipal AuthenticatedActor actor, @PathVariable UUID versionId) {
    return access.accessQueue(actor, versionId);
  }
  @PostMapping("/course-access-requests/{requestId}/decision")
  public Map<String, Object> decide(@AuthenticationPrincipal AuthenticatedActor actor, @PathVariable UUID requestId,
      @RequestBody Map<String, Object> body) {
    access.decideAccess(actor, requestId, body); return Map.of("decided", true);
  }
  @PostMapping("/course-versions/{versionId}/invitations")
  public Map<String, Object> invite(@AuthenticationPrincipal AuthenticatedActor actor, @PathVariable UUID versionId,
      @RequestBody Map<String, Object> body) {
    return access.invite(actor, versionId, body);
  }
  @PostMapping("/course-invitations/accept")
  public Map<String, Object> accept(@AuthenticationPrincipal AuthenticatedActor actor, @RequestBody Map<String, Object> body) {
    access.acceptInvitation(actor, RequestValues.requiredText(body, "token", 128)); return Map.of("accepted", true);
  }
  @PutMapping("/course-versions/{versionId}/sale-policy")
  public Map<String, Object> policy(@AuthenticationPrincipal AuthenticatedActor actor, @PathVariable UUID versionId,
      @RequestBody Map<String, Object> body) {
    access.setSalePolicy(actor, versionId, body); return Map.of("updated", true);
  }

  @GetMapping("/course-versions/{versionId}/sale-policy")
  public Map<String,Object> salePolicy(@AuthenticationPrincipal AuthenticatedActor actor, @PathVariable UUID versionId) {
    return access.salePolicy(actor, versionId);
  }
}

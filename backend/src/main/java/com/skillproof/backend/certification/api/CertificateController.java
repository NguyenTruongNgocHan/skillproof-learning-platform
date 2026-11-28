package com.skillproof.backend.certification.api;

import com.skillproof.backend.certification.api.model.CertificateRevokeRequest;
import com.skillproof.backend.certification.application.CertificateLifecycleService;
import com.skillproof.backend.identity.domain.AuthenticatedActor;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class CertificateController {
  private final CertificateLifecycleService certificates;
  public CertificateController(CertificateLifecycleService certificates) { this.certificates = certificates; }

  @GetMapping("/me/certificates")
  public List<Map<String, Object>> mine(@AuthenticationPrincipal AuthenticatedActor actor) {
    return certificates.myCertificates(actor);
  }

  @PostMapping("/certificates/{certificateId}/revoke")
  public Map<String, Object> revoke(@AuthenticationPrincipal AuthenticatedActor actor,
      @PathVariable UUID certificateId, @RequestBody CertificateRevokeRequest request) {
    return Map.of("chainOperationId", certificates.revoke(actor, certificateId, request.toValues()));
  }
}

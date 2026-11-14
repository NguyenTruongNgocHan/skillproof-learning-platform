package com.skillproof.backend.certification.api;

import com.skillproof.backend.certification.application.*;
import java.util.*;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
public class CertificateWorkflowController {
  private final CertificateAutomation automation;
  private final CertificateService certificates;
  private final CertificateLifecycleService lifecycle;

  public CertificateWorkflowController(
      CertificateAutomation a, CertificateService c, CertificateLifecycleService l) {
    automation = a;
    certificates = c;
    lifecycle = l;
  }

  public record Policy(String issuanceMode, Integer validDays, UUID templateId) {}

  @PutMapping("/certification-programs/{id}/issuance-policy")
  public void policy(Authentication a, @PathVariable UUID id, @RequestBody Policy p) {
    automation.policy((UUID) a.getPrincipal(), id, p.issuanceMode(), p.validDays(), p.templateId());
  }

  @GetMapping("/public/certificates/{serial}/verification")
  public Map<String, Object> verify(@PathVariable String serial) {
    return lifecycle.verify(certificates.verify(serial));
  }
}

package com.skillproof.backend.certification.api;

import com.skillproof.backend.certification.application.CertificateTemplateService;
import java.util.*;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/organizations/{org}/certificate-templates")
public class CertificateTemplateController {
  private final CertificateTemplateService s;

  public CertificateTemplateController(CertificateTemplateService s) {
    this.s = s;
  }

  @PostMapping
  public UUID create(
      Authentication a,
      @PathVariable UUID org,
      @RequestBody CertificateTemplateService.Template t) {
    return s.create((UUID) a.getPrincipal(), org, t);
  }

  @GetMapping
  public List<Map<String, Object>> list(Authentication a, @PathVariable UUID org) {
    return s.list((UUID) a.getPrincipal(), org);
  }
}

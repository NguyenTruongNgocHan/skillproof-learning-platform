package com.skillproof.backend.certification.api;

import com.skillproof.backend.certification.application.PublicCertificateVerificationService;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Public credential lookup used by certificate links and QR codes. */
@RestController
@RequestMapping("/api/v1/public/certificates")
public class PublicCertificateController {
  private final PublicCertificateVerificationService verification;

  public PublicCertificateController(PublicCertificateVerificationService verification) {
    this.verification = verification;
  }

  @GetMapping("/{credentialId}")
  public Map<String,Object> verify(@PathVariable String credentialId) {
    return verification.verify(credentialId);
  }
}

package com.skillproof.backend.certification.api;

import com.skillproof.backend.certification.api.model.CertificateIssueRequest;
import com.skillproof.backend.certification.api.model.CertificationProgramRequest;
import com.skillproof.backend.certification.api.model.DecisionRequest;
import com.skillproof.backend.certification.application.CertificationProgramService;
import com.skillproof.backend.certification.application.CertificateLifecycleService;
import com.skillproof.backend.identity.domain.AuthenticatedActor;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class CertificationProgramController {
  private final CertificationProgramService programs;
  private final CertificateLifecycleService certificates;
  public CertificationProgramController(CertificationProgramService programs, CertificateLifecycleService certificates) {
    this.programs = programs; this.certificates = certificates;
  }

  @PostMapping("/course-versions/{versionId}/certification-programs")
  @ResponseStatus(HttpStatus.CREATED)
  public Map<String, Object> create(@AuthenticationPrincipal AuthenticatedActor actor,
      @PathVariable UUID versionId, @RequestBody CertificationProgramRequest request) {
    return Map.of("programId", programs.create(actor, versionId, request.toValues()));
  }

  @PostMapping("/certification-programs/{programId}/submit")
  public Map<String, Object> submit(@AuthenticationPrincipal AuthenticatedActor actor,
      @PathVariable UUID programId) {
    programs.submit(actor, programId);
    return Map.of("status", "PENDING_ADMIN");
  }

  @GetMapping("/organizations/{organizationId}/certification-programs")
  public List<Map<String,Object>> organizationPrograms(@AuthenticationPrincipal AuthenticatedActor actor,
      @PathVariable UUID organizationId) {
    return programs.listForOrganization(actor,organizationId);
  }

  @GetMapping("/admin/certification-programs")
  public List<Map<String, Object>> queue(@AuthenticationPrincipal AuthenticatedActor actor) {
    return programs.queue(actor);
  }

  @PostMapping("/admin/certification-programs/{programId}/decision")
  public Map<String, Object> decide(@AuthenticationPrincipal AuthenticatedActor actor,
      @PathVariable UUID programId, @RequestBody DecisionRequest request) {
    programs.decide(actor, programId, request.toValues());
    return Map.of("decided", true);
  }

  @GetMapping("/certification-programs/{programId}/eligible-enrollments")
  public List<Map<String,Object>> eligibleEnrollments(@AuthenticationPrincipal AuthenticatedActor actor,
      @PathVariable UUID programId) {
    return certificates.eligibleEnrollments(actor,programId);
  }

  @PostMapping("/certification-programs/{programId}/enrollments/{enrollmentId}/issue")
  public Map<String, Object> issue(@AuthenticationPrincipal AuthenticatedActor actor,
      @PathVariable UUID programId, @PathVariable UUID enrollmentId,
      @RequestBody CertificateIssueRequest request) {
    return certificates.issueForEligibleEnrollment(actor,programId,enrollmentId,request.metadataUri());
  }
}

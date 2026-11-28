package com.skillproof.backend.discovery.application;

import com.skillproof.backend.common.domain.BusinessException;
import com.skillproof.backend.discovery.infrastructure.PrivacyJdbcRepository;
import com.skillproof.backend.identity.domain.AuthenticatedActor;
import com.skillproof.backend.organization.application.PermissionService;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;

/** Consent-gated research aggregate queries. */
@Service
public class ResearchAnalyticsService {
  private final PrivacyJdbcRepository repository;
  private final PermissionService permissions;
  public ResearchAnalyticsService(PrivacyJdbcRepository repository, PermissionService permissions) {
    this.repository = repository; this.permissions = permissions;
  }
  public List<Map<String, Object>> aggregates(AuthenticatedActor actor, String purpose) {
    permissions.requireAdmin(actor);
    if (!ResearchConsentService.PURPOSES.contains(purpose)) throw BusinessException.badRequest("INVALID_CONSENT_PURPOSE", "Unsupported research purpose");
    if (!repository.hasApprovedResearchAccess(actor.userId(), purpose)) throw BusinessException.forbidden("RESEARCH_ACCESS_NOT_APPROVED", "An approved research access request is required");
    return repository.researchAggregate(purpose);
  }
}

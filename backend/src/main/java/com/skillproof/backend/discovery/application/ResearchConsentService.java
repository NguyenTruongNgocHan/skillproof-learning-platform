package com.skillproof.backend.discovery.application;

import com.skillproof.backend.common.domain.BusinessException;
import com.skillproof.backend.discovery.infrastructure.PrivacyJdbcRepository;
import com.skillproof.backend.identity.domain.AuthenticatedActor;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Versioned learner consent for product analytics, learning research, and recommendations. */
@Service
public class ResearchConsentService {
  public static final Set<String> PURPOSES = Set.of("PRODUCT_ANALYTICS", "LEARNING_RESEARCH", "RECOMMENDATIONS");
  private final PrivacyJdbcRepository repository;
  public ResearchConsentService(PrivacyJdbcRepository repository) { this.repository = repository; }
  public List<Map<String, Object>> mine(AuthenticatedActor actor) { return repository.consents(actor.userId()); }

  @Transactional
  public UUID record(AuthenticatedActor actor, Map<String, Object> body) {
    String purpose = required(body, "purpose", 80);
    String version = required(body, "consentVersion", 40);
    if (!PURPOSES.contains(purpose)) throw BusinessException.badRequest("INVALID_CONSENT_PURPOSE", "Unsupported consent purpose");
    if (!(body.get("granted") instanceof Boolean granted)) throw BusinessException.badRequest("CONSENT_DECISION_REQUIRED", "granted must be boolean");
    return repository.recordConsent(actor.userId(), purpose, version, granted);
  }
  private String required(Map<String, Object> body, String key, int max) {
    Object value = body.get(key);
    if (value == null || String.valueOf(value).isBlank() || String.valueOf(value).length() > max)
      throw BusinessException.badRequest("INVALID_" + key.toUpperCase(), key + " is required");
    return String.valueOf(value).trim();
  }
}

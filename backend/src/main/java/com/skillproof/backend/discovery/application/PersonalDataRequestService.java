package com.skillproof.backend.discovery.application;

import com.skillproof.backend.common.domain.BusinessException;
import com.skillproof.backend.discovery.infrastructure.PrivacyJdbcRepository;
import com.skillproof.backend.identity.domain.AuthenticatedActor;
import com.skillproof.backend.identity.domain.UserRole;
import com.skillproof.backend.identity.application.LearningAccountPolicy;
import com.skillproof.backend.organization.application.PermissionService;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Learner export/deletion requests and their administrator review lifecycle. */
@Service
public class PersonalDataRequestService {
  private static final Set<String> REQUEST_TYPES = Set.of("EXPORT", "DELETE", "RESEARCH_ACCESS");
  private final PrivacyJdbcRepository repository;
  private final PermissionService permissions;
  public PersonalDataRequestService(PrivacyJdbcRepository repository, PermissionService permissions) {
    this.repository = repository; this.permissions = permissions;
  }

  @Transactional
  public UUID create(AuthenticatedActor actor, Map<String, Object> body) {
    String type = required(body, "requestType", 20);
    if (!REQUEST_TYPES.contains(type)) throw BusinessException.badRequest("INVALID_DATA_REQUEST", "Unsupported data request type");
    if ("DELETE".equals(type)) LearningAccountPolicy.requireLearningCapability(actor);
    String purpose = null;
    if ("RESEARCH_ACCESS".equals(type)) {
      purpose = required(body, "purpose", 80);
      if (!ResearchConsentService.PURPOSES.contains(purpose)) throw BusinessException.badRequest("INVALID_CONSENT_PURPOSE", "Unsupported research purpose");
    }
    return repository.createDataRequest(actor.userId(), type, purpose, optional(body, "reason", 4000));
  }

  public List<Map<String, Object>> mine(AuthenticatedActor actor) { return repository.ownRequests(actor.userId()); }

  @Transactional
  public void cancel(AuthenticatedActor actor, UUID id) {
    if (!repository.ownsRequest(id, actor.userId())) throw BusinessException.notFound("DATA_REQUEST_NOT_FOUND", "Data request does not exist");
    if (!repository.cancelRequest(id, actor.userId())) throw BusinessException.conflict("DATA_REQUEST_NOT_CANCELLABLE", "Only pending requests can be cancelled");
  }

  @Transactional
  public Map<String, Object> export(AuthenticatedActor actor, UUID requestId) {
    if (!"EXPORT".equals(approvedType(actor, requestId))) throw BusinessException.conflict("EXPORT_NOT_APPROVED", "An approved EXPORT request is required");
    Map<String, Object> result = new java.util.LinkedHashMap<>();
    result.put("account", repository.exportAccount(actor.userId()));
    result.put("learning", repository.exportLearning(actor.userId()));
    result.put("preferences", repository.exportPreferences(actor.userId()));
    result.put("interests", repository.exportInterests(actor.userId()));
    result.put("talentSkills", repository.exportTalent(actor.userId()));
    if (repository.completeRequest(requestId, actor.userId()) != 1) throw BusinessException.conflict("DATA_REQUEST_CHANGED", "Data request status changed; retry");
    return result;
  }

  @Transactional
  public void anonymize(AuthenticatedActor actor, UUID requestId) {
    LearningAccountPolicy.requireLearningCapability(actor);
    if (!"DELETE".equals(approvedType(actor, requestId))) throw BusinessException.conflict("DELETE_NOT_APPROVED", "An approved DELETE request is required");
    repository.anonymizeLearner(actor.userId());
    if (repository.completeRequest(requestId, actor.userId()) != 1) throw BusinessException.conflict("DATA_REQUEST_CHANGED", "Data request status changed; retry");
  }

  public List<Map<String, Object>> queue(AuthenticatedActor actor) { permissions.requireAdmin(actor); return repository.pendingRequests(); }

  @Transactional
  public void decide(AuthenticatedActor actor, UUID requestId, boolean approved) {
    permissions.requireAdmin(actor);
    if (repository.decideRequest(requestId, actor.userId(), approved) != 1) throw BusinessException.conflict("DATA_REQUEST_NOT_PENDING", "Request is no longer pending");
  }

  private String approvedType(AuthenticatedActor actor, UUID requestId) {
    try { return repository.approvedRequestType(requestId, actor.userId()); }
    catch (EmptyResultDataAccessException ex) { throw BusinessException.forbidden("APPROVED_DATA_REQUEST_REQUIRED", "A matching approved request is required"); }
  }
  private String required(Map<String, Object> body, String key, int max) {
    Object value = body.get(key);
    if (value == null || String.valueOf(value).isBlank() || String.valueOf(value).length() > max)
      throw BusinessException.badRequest("INVALID_" + key.toUpperCase(), key + " is required");
    return String.valueOf(value).trim();
  }
  private String optional(Map<String, Object> body, String key, int max) {
    Object value = body.get(key); if (value == null) return null;
    String text = String.valueOf(value).trim();
    if (text.length() > max) throw BusinessException.badRequest("FIELD_TOO_LONG", key + " is too long");
    return text.isEmpty() ? null : text;
  }
}

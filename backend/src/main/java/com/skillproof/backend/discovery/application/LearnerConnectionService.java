package com.skillproof.backend.discovery.application;

import com.skillproof.backend.common.domain.BusinessException;
import com.skillproof.backend.discovery.infrastructure.PrivacyJdbcRepository;
import com.skillproof.backend.identity.domain.AuthenticatedActor;
import com.skillproof.backend.identity.domain.UserRole;
import com.skillproof.backend.organization.application.PermissionService;
import com.skillproof.backend.organization.domain.OrganizationAuthority;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Organization-to-learner connection requests, governed by learner contact preferences. */
@Service
public class LearnerConnectionService {
  private final PrivacyJdbcRepository repository;
  private final PermissionService permissions;
  public LearnerConnectionService(PrivacyJdbcRepository repository, PermissionService permissions) {
    this.repository = repository; this.permissions = permissions;
  }
  @Transactional
  public UUID request(AuthenticatedActor actor, UUID organizationId, UUID learnerId, String message) {
    permissions.requireOrganizationAuthority(actor, organizationId, OrganizationAuthority.MANAGE_MEMBERS);
    if (actor.role() != UserRole.ORGANIZER && actor.role() != UserRole.ADMIN) throw BusinessException.forbidden("ORGANIZER_REQUIRED", "Only organization members can request a learner connection");
    if (!repository.learner(learnerId)) throw BusinessException.notFound("LEARNER_NOT_FOUND", "Active learner does not exist");
    if (!repository.mayContact(learnerId)) throw BusinessException.forbidden("LEARNER_CONTACT_DISABLED", "Learner does not allow organization contact");
    try {
      UUID id = repository.createConnection(organizationId, learnerId, actor.userId(), message);
      if (id == null) throw BusinessException.conflict("CONNECTION_ALREADY_OPEN", "A connection request is already active");
      return id;
    } catch (EmptyResultDataAccessException ex) {
      throw BusinessException.conflict("CONNECTION_ALREADY_OPEN", "A connection request is already active");
    }
  }
  public List<Map<String, Object>> mine(AuthenticatedActor actor) { return repository.connections(actor.userId()); }
  public List<Map<String, Object>> organization(AuthenticatedActor actor, UUID organizationId) {
    permissions.requireOrganizationAuthority(actor, organizationId, OrganizationAuthority.MANAGE_MEMBERS);
    return repository.organizationConnections(organizationId);
  }
  @Transactional
  public void decide(AuthenticatedActor actor, UUID connectionId, String decision) {
    if (actor.role() != UserRole.LEARNER && actor.role() != UserRole.ORGANIZER) throw BusinessException.forbidden("LEARNER_REQUIRED", "Only the target learning account can decide this connection request");
    if (!Set.of("ACCEPTED", "DECLINED", "REVOKED", "BLOCKED").contains(decision)) throw BusinessException.badRequest("INVALID_CONNECTION_DECISION", "Unsupported connection decision");
    if (repository.decideConnection(connectionId, actor.userId(), decision) != 1) throw BusinessException.conflict("CONNECTION_NOT_PENDING", "Connection request is no longer eligible for this decision");
  }
}

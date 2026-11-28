package com.skillproof.backend.organization.application;

import com.skillproof.backend.common.application.RequestValues;
import com.skillproof.backend.common.domain.BusinessException;
import com.skillproof.backend.identity.domain.AuthenticatedActor;
import com.skillproof.backend.organization.infrastructure.OrganizationGovernanceJdbcRepository;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OrganizationGovernanceService {
  private final OrganizationGovernanceJdbcRepository repository;
  private final PermissionService permissions;

  public OrganizationGovernanceService(OrganizationGovernanceJdbcRepository repository, PermissionService permissions) {
    this.repository = repository;
    this.permissions = permissions;
  }

  public List<Map<String, Object>> list(AuthenticatedActor actor) {
    permissions.requireAdmin(actor);
    return repository.list();
  }

  @Transactional
  public void changeStatus(AuthenticatedActor actor, UUID organizationId, boolean suspend, Map<String, Object> body) {
    permissions.requireAdmin(actor);
    String reason = RequestValues.requiredText(body, "reason", 10000);
    int changed = repository.changeStatus(organizationId, actor.userId(), suspend, reason);
    if (changed != 1) {
      throw BusinessException.conflict("ORGANIZATION_STATUS_TRANSITION_INVALID",
          suspend ? "Only approved organizations can be suspended" : "Only suspended organizations can be restored");
    }
  }
}

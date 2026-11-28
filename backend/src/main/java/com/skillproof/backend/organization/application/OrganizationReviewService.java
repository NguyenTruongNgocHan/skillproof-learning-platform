package com.skillproof.backend.organization.application;

import com.skillproof.backend.common.application.RequestValues;
import com.skillproof.backend.common.domain.BusinessException;
import com.skillproof.backend.identity.domain.AuthenticatedActor;
import com.skillproof.backend.notification.application.NotificationCommand;
import com.skillproof.backend.notification.application.NotificationService;
import com.skillproof.backend.organization.infrastructure.OrganizationJdbcRepository;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Admin queue and decision workflow for organization profile revisions. */
@Service
public class OrganizationReviewService {
  private final OrganizationJdbcRepository repository;
  private final PermissionService permissions;
  private final NotificationService notifications;

  public OrganizationReviewService(OrganizationJdbcRepository repository, PermissionService permissions,
      NotificationService notifications) {
    this.repository = repository;
    this.permissions = permissions;
    this.notifications = notifications;
  }

  public List<Map<String, Object>> queue(AuthenticatedActor actor) {
    permissions.requireAdmin(actor);
    return repository.reviewQueue();
  }

  public List<Map<String,Object>> revisions(AuthenticatedActor actor, UUID organizationId) {
    permissions.requireAdmin(actor);
    return repository.revisions(organizationId);
  }

  @Transactional
  public void decide(AuthenticatedActor actor, UUID organizationId, UUID revisionId,
      Map<String, Object> body) {
    permissions.requireAdmin(actor);
    Map<String, Object> current = repository.organization(organizationId);
    if (!revisionId.equals(current.get("current_revision_id"))) {
      throw BusinessException.conflict("REVISION_NOT_CURRENT", "Only the organization's current revision may be reviewed");
    }
    boolean approved = RequestValues.bool(body, "approved", false);
    String reason = approved
        ? RequestValues.optionalText(body, "reason", 10000)
        : RequestValues.requiredText(body, "reason", 10000);
    int updated = repository.decide(organizationId, revisionId, actor.userId(), approved, reason);
    if (updated != 1) {
      throw BusinessException.conflict("REVISION_NOT_PENDING", "Organization revision is no longer pending");
    }
    UUID owner = repository.owner(organizationId);
    notifications.notify(new NotificationCommand(owner, "ORGANIZATION_REVIEW_DECISION",
        "ORGANIZATION_REVISION", revisionId,
        Map.of("organizationId", organizationId.toString(), "approved", approved,
            "reason", reason == null ? "" : reason), Set.of("IN_APP")));
  }
}

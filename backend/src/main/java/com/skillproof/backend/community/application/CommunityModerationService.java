package com.skillproof.backend.community.application;

import com.skillproof.backend.common.application.RequestValues;
import com.skillproof.backend.common.domain.BusinessException;
import com.skillproof.backend.community.infrastructure.CommunityJdbcRepository;
import com.skillproof.backend.identity.domain.AuthenticatedActor;
import com.skillproof.backend.motivation.application.MotivationService;
import com.skillproof.backend.motivation.domain.MotivationEventType;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Admin review and abuse-report decisions for community content. */
@Service
public class CommunityModerationService {
  private final CommunityJdbcRepository repository;
  private final com.skillproof.backend.organization.application.PermissionService permissions;
  private final MotivationService motivation;

  public CommunityModerationService(CommunityJdbcRepository repository,
      com.skillproof.backend.organization.application.PermissionService permissions,
      MotivationService motivation) {
    this.repository = repository;
    this.permissions = permissions;
    this.motivation = motivation;
  }

  @Transactional
  public void reviewRevision(AuthenticatedActor actor, UUID revisionId, Map<String, Object> body) {
    permissions.requireAdmin(actor);
    boolean approved = RequestValues.bool(body, "approved", false);
    UUID authorId = repository.revisionAuthor(revisionId);
    if (repository.review(revisionId, actor.userId(), approved,
        RequestValues.optionalText(body, "reason", 10000)) != 1) {
      throw BusinessException.conflict("REVISION_NOT_PENDING", "Community revision is no longer pending review");
    }
    if (approved) {
      motivation.awardForEvent(authorId, MotivationEventType.COMMUNITY_CONTRIBUTION_APPROVED,
          "COMMUNITY_REVISION", revisionId, Instant.now());
    }
  }

  public List<Map<String, Object>> reviewQueue(AuthenticatedActor actor) {
    permissions.requireAdmin(actor);
    return repository.reviewQueue();
  }

  public List<Map<String, Object>> reports(AuthenticatedActor actor) {
    permissions.requireAdmin(actor);
    return repository.reports();
  }

  @Transactional
  public void moderateReport(AuthenticatedActor actor, UUID reportId, Map<String, Object> body) {
    permissions.requireAdmin(actor);
    String status = RequestValues.requiredText(body, "status", 16);
    if (!List.of("RESOLVED", "DISMISSED").contains(status)) {
      throw BusinessException.badRequest("INVALID_REPORT_STATUS", "Status must be RESOLVED or DISMISSED");
    }
    int updated = repository.moderate(reportId, actor.userId(), status,
        RequestValues.optionalText(body, "resolution", 10000));
    if (updated != 1) {
      throw BusinessException.conflict("REPORT_NOT_OPEN", "Report is no longer open");
    }
  }
}

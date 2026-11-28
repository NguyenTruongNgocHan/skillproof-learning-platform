package com.skillproof.backend.community.application;

import com.skillproof.backend.common.domain.BusinessException;
import com.skillproof.backend.community.infrastructure.CommunityJdbcRepository;
import com.skillproof.backend.identity.domain.AuthenticatedActor;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Component;

/** Shared publication and visibility checks for community interactions. */
@Component
public class CommunityAccessPolicy {
  private final CommunityJdbcRepository repository;
  public CommunityAccessPolicy(CommunityJdbcRepository repository) { this.repository = repository; }

  public void requireAuthor(AuthenticatedActor actor, UUID contentId) {
    if (!actor.userId().equals(repository.creator(contentId))) {
      throw BusinessException.forbidden("CONTENT_AUTHOR_REQUIRED", "Only content author may edit this content");
    }
  }

  public void requireCanInteract(AuthenticatedActor actor, UUID contentId) {
    Map<String, Object> content = repository.context(contentId);
    if (!"PUBLISHED".equals(content.get("status"))) {
      throw BusinessException.notFound("COMMUNITY_CONTENT_NOT_FOUND", "Content is not published");
    }
    String visibility = String.valueOf(content.get("visibility"));
    if (actor == null) {
      if ("PUBLIC".equals(visibility)) return;
      throw BusinessException.unauthorized("AUTHENTICATION_REQUIRED", "Authentication is required for this content");
    }
    if (actor.userId().equals(content.get("author_user_id"))) return;
    if ("PRIVATE".equals(visibility) && !actor.userId().equals(content.get("author_user_id"))) {
      throw BusinessException.forbidden("CONTENT_PRIVATE", "Content is private");
    }
    if ("PAID".equals(visibility) && !repository.hasPaidAccess(actor.userId(), contentId)) {
      throw BusinessException.forbidden("PURCHASE_REQUIRED", "Purchase is required");
    }
    if ("INVITE_ONLY".equals(visibility) && !repository.hasAcceptedInvitation(contentId, actor.userId())
        && !repository.hasApprovedAccessRequest(contentId, actor.userId())) {
      throw BusinessException.forbidden("INVITATION_REQUIRED", "Invitation or approved access request is required");
    }
  }
}


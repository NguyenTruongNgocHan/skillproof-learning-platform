package com.skillproof.backend.organization.application;

import com.skillproof.backend.common.domain.BusinessException;
import com.skillproof.backend.identity.domain.AccountStatus;
import com.skillproof.backend.identity.domain.AuthenticatedActor;
import com.skillproof.backend.identity.domain.UserRole;
import com.skillproof.backend.organization.domain.CoursePermission;
import com.skillproof.backend.organization.domain.OrganizationAuthority;
import java.util.UUID;
import org.springframework.stereotype.Service;

@Service
public class PermissionService {
  private final AuthorizationQuery authorization;
  public PermissionService(AuthorizationQuery authorization) { this.authorization = authorization; }

  public void requireAdmin(AuthenticatedActor actor) {
    requireActive(actor);
    if (actor.role() != UserRole.ADMIN) {
      throw BusinessException.forbidden("ADMIN_REQUIRED", "Administrator permission is required");
    }
  }

  public void requireOrganizationAuthority(
      AuthenticatedActor actor, UUID organizationId, OrganizationAuthority authority) {
    requireActive(actor);
    if (actor.role() == UserRole.ADMIN) return;
    if (actor.role() != UserRole.ORGANIZER
        || !authorization.hasOrganizationAuthority(actor.userId(), organizationId, authority)) {
      throw BusinessException.forbidden(
          "ORGANIZATION_PERMISSION_REQUIRED", "Required organization authority is missing");
    }
  }

  public void requireCoursePermission(
      AuthenticatedActor actor, UUID courseId, CoursePermission permission) {
    requireActive(actor);
    if (actor.role() == UserRole.ADMIN) return;
    if (authorization.isCourseAuthor(actor.userId(), courseId)) return;
    if (actor.role() != UserRole.ORGANIZER
        || !authorization.hasCoursePermission(actor.userId(), courseId, permission)) {
      throw BusinessException.forbidden(
          "COURSE_PERMISSION_REQUIRED", "Required course-scoped permission is missing");
    }
  }

  public void requireCourseAnalytics(AuthenticatedActor actor, UUID courseId) {
    requireActive(actor);
    if (actor.role() == UserRole.ADMIN
        || authorization.isCourseAuthor(actor.userId(), courseId)
        || authorization.hasCourseAnalyticsAccess(actor.userId(), courseId)) {
      return;
    }
    throw BusinessException.forbidden(
        "COURSE_ANALYTICS_PERMISSION_REQUIRED",
        "Course author or organization analytics authority is required");
  }

  public void requireLearnerOrSelf(AuthenticatedActor actor, UUID targetUserId) {
    requireActive(actor);
    if (actor.role() != UserRole.ADMIN && !actor.userId().equals(targetUserId)) {
      throw BusinessException.forbidden("SELF_ACCESS_ONLY", "You may only access your own record");
    }
  }

  private void requireActive(AuthenticatedActor actor) {
    if (actor == null || actor.status() != AccountStatus.ACTIVE) {
      throw BusinessException.unauthorized("ACCOUNT_NOT_ACTIVE", "An active account is required");
    }
  }
}

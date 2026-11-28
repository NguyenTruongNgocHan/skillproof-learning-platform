package com.skillproof.backend.organization.application;

import com.skillproof.backend.organization.domain.CoursePermission;
import com.skillproof.backend.organization.domain.OrganizationAuthority;
import java.util.UUID;

public interface AuthorizationQuery {
  boolean hasOrganizationAuthority(UUID actorId, UUID organizationId, OrganizationAuthority authority);
  boolean hasCoursePermission(UUID actorId, UUID courseId, CoursePermission permission);
  boolean hasCourseAnalyticsAccess(UUID actorId, UUID courseId);
  boolean isCourseAuthor(UUID actorId, UUID courseId);
  boolean isActiveMember(UUID actorId, UUID organizationId);
}

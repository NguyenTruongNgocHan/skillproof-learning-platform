package com.skillproof.backend.organization;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.skillproof.backend.common.domain.BusinessException;
import com.skillproof.backend.identity.domain.AccountStatus;
import com.skillproof.backend.identity.domain.AuthenticatedActor;
import com.skillproof.backend.identity.domain.UserRole;
import com.skillproof.backend.organization.application.AuthorizationQuery;
import com.skillproof.backend.organization.application.PermissionService;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class PermissionServiceCourseAnalyticsTest {
  private final AuthorizationQuery authorization = mock(AuthorizationQuery.class);
  private final PermissionService permissions = new PermissionService(authorization);
  private final UUID courseId = UUID.randomUUID();

  @Test void adminCanViewCourseAnalyticsWithoutOrganizationGrant() {
    assertDoesNotThrow(() -> permissions.requireCourseAnalytics(actor(UserRole.ADMIN), courseId));
    verifyNoInteractions(authorization);
  }

  @Test void activeCourseAuthorCanViewAnalyticsForOwnCourse() {
    AuthenticatedActor actor = actor(UserRole.ORGANIZER);
    when(authorization.isCourseAuthor(actor.userId(), courseId)).thenReturn(true);
    assertDoesNotThrow(() -> permissions.requireCourseAnalytics(actor, courseId));
  }

  @Test void organizationAnalyticsGrantAllowsMemberToViewCourseAnalytics() {
    AuthenticatedActor actor = actor(UserRole.ORGANIZER);
    when(authorization.hasCourseAnalyticsAccess(actor.userId(), courseId)).thenReturn(true);
    assertDoesNotThrow(() -> permissions.requireCourseAnalytics(actor, courseId));
  }

  @Test void unauthorizedOrganizerIsRejected() {
    BusinessException error = assertThrows(BusinessException.class,
        () -> permissions.requireCourseAnalytics(actor(UserRole.ORGANIZER), courseId));
    assertEquals("COURSE_ANALYTICS_PERMISSION_REQUIRED", error.code());
  }

  @Test void inactiveAccountIsRejectedBeforeCheckingGrants() {
    AuthenticatedActor actor = new AuthenticatedActor(UUID.randomUUID(), UUID.randomUUID(), "organizer@example.test", UserRole.ORGANIZER, AccountStatus.PENDING_VERIFICATION);
    BusinessException error = assertThrows(BusinessException.class,
        () -> permissions.requireCourseAnalytics(actor, courseId));
    assertEquals("ACCOUNT_NOT_ACTIVE", error.code());
    verifyNoInteractions(authorization);
  }

  private AuthenticatedActor actor(UserRole role) {
    return new AuthenticatedActor(UUID.randomUUID(), UUID.randomUUID(), "user@example.test", role, AccountStatus.ACTIVE);
  }
}

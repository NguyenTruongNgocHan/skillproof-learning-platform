package com.skillproof.backend.course.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.skillproof.backend.common.domain.BusinessException;
import com.skillproof.backend.course.infrastructure.CourseJdbcRepository;
import com.skillproof.backend.identity.domain.AccountStatus;
import com.skillproof.backend.identity.domain.AuthenticatedActor;
import com.skillproof.backend.identity.domain.UserRole;
import com.skillproof.backend.organization.application.PermissionService;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class CourseAuthoringLifecycleTest {
  private final CourseJdbcRepository repository = mock(CourseJdbcRepository.class);
  private final PermissionService permissions = mock(PermissionService.class);
  private final LessonContentInitializer lessonContent = mock(LessonContentInitializer.class);
  private final CourseAuthoringService service = new CourseAuthoringService(repository, permissions, lessonContent);
  private final AuthenticatedActor author = new AuthenticatedActor(UUID.randomUUID(), null,
      "author@example.test", UserRole.ORGANIZER, AccountStatus.ACTIVE);

  @Test
  void rejectsDuplicateSlugBeforeUpdatingCourse() {
    UUID courseId = UUID.randomUUID();
    when(repository.courseStatusForUpdate(courseId)).thenReturn("PUBLISHED");
    when(repository.slugInUse("course-new", courseId)).thenReturn(true);

    BusinessException error = assertThrows(BusinessException.class,
        () -> service.updateCourse(author, courseId, Map.of("slug", "course-new")));

    assertEquals("COURSE_SLUG_IN_USE", error.code());
    verify(repository, never()).updateCourseSlug(courseId, "course-new");
  }

  @Test
  void archivesPublishedCourseButDoesNotDeleteItsLearningHistory() {
    UUID courseId = UUID.randomUUID();
    when(repository.courseStatusForUpdate(courseId)).thenReturn("PUBLISHED");
    when(repository.archiveCourse(courseId)).thenReturn(1);

    service.archiveCourse(author, courseId);

    verify(repository).archiveCourse(courseId);
  }

  @Test
  void doesNotArchiveCourseWhileReviewIsInProgress() {
    UUID courseId = UUID.randomUUID();
    when(repository.courseStatusForUpdate(courseId)).thenReturn("PENDING_REVIEW");

    BusinessException error = assertThrows(BusinessException.class,
        () -> service.archiveCourse(author, courseId));

    assertEquals("COURSE_STATUS_LOCKED", error.code());
    verify(repository, never()).archiveCourse(courseId);
  }
}

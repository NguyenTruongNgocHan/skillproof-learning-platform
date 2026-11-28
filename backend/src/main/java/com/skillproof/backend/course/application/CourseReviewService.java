package com.skillproof.backend.course.application;

import com.skillproof.backend.common.domain.BusinessException;
import com.skillproof.backend.course.infrastructure.CourseJdbcRepository;
import com.skillproof.backend.identity.domain.AuthenticatedActor;
import com.skillproof.backend.organization.application.PermissionService;
import com.skillproof.backend.organization.domain.CoursePermission;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Course-version review submission and administrator decisions. */
@Service
public class CourseReviewService {
  private final CourseJdbcRepository repository;
  private final PermissionService permissions;

  public CourseReviewService(CourseJdbcRepository repository, PermissionService permissions) {
    this.repository = repository;
    this.permissions = permissions;
  }

  @Transactional
  public void submit(AuthenticatedActor actor, UUID versionId) {
    Map<String, Object> version = repository.getVersion(versionId);
    permissions.requireCoursePermission(actor, (UUID) version.get("course_id"), CoursePermission.PUBLISH);
    repository.ensureEditableVersion(versionId);
    if (!repository.hasPublishableStructure(versionId)) {
      throw BusinessException.conflict("COURSE_CONTENT_REQUIRED", "A course needs at least one module and lesson before review");
    }
    repository.submitReview(versionId);
  }

  @Transactional
  public void decide(AuthenticatedActor actor, UUID versionId, Map<String, Object> decision) {
    permissions.requireAdmin(actor);
    repository.review(versionId, actor.userId(), com.skillproof.backend.common.application.RequestValues.bool(decision, "approved", false),
        com.skillproof.backend.common.application.RequestValues.optionalText(decision, "reason", 10000));
  }

  public List<Map<String, Object>> queue(AuthenticatedActor actor) {
    permissions.requireAdmin(actor);
    return repository.reviewQueue();
  }
}

package com.skillproof.backend.course.application;

import com.skillproof.backend.common.domain.BusinessException;
import com.skillproof.backend.course.infrastructure.CourseJdbcRepository;
import com.skillproof.backend.identity.domain.AuthenticatedActor;
import com.skillproof.backend.identity.domain.UserRole;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;

/** Public catalog and course-version outline queries. */
@Service
public class CourseCatalogService {
  private final CourseJdbcRepository repository;
  public CourseCatalogService(CourseJdbcRepository repository) { this.repository = repository; }

  public List<Map<String, Object>> catalog(String query, int limit, int offset) {
    return repository.listPublished(query, Math.min(100, Math.max(1, limit)), Math.max(0, offset));
  }

  public Map<String, Object> outline(AuthenticatedActor actor, UUID versionId) {
    if (!repository.canView(versionId, actor.userId()) && actor.role() != UserRole.ADMIN) {
      throw BusinessException.notFound("COURSE_VERSION_NOT_FOUND", "Course version is not available");
    }
    Map<String, Object> result = new LinkedHashMap<>();
    result.put("courseVersion", repository.outlineHeader(versionId));
    result.put("items", repository.outlineItems(versionId));
    return result;
  }
}

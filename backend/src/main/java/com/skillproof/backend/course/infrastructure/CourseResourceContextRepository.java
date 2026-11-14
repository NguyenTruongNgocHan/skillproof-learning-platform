package com.skillproof.backend.course.infrastructure;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface CourseResourceContextRepository extends JpaRepository<CourseResourceEntity, UUID> {

  long countByModuleId(UUID moduleId);

  @Query(
      """
      select count(resource) from CourseResourceEntity resource, CourseModuleEntity module
      where resource.moduleId = module.id and module.versionId = :versionId
        and resource.requiredForCompletion = true
      """)
  long countByVersionId(UUID versionId);

  @Query(
      """
select count(resource) from CourseResourceEntity resource, CourseModuleEntity module
where resource.moduleId = module.id and module.versionId = :versionId
  and (:requireAll = true or resource.requiredForCompletion = true)
""")
  long countForCompletionByVersionId(UUID versionId, boolean requireAll);

  @Query(
      value = """
          SELECT count(*)
          FROM resource_progress rp
          JOIN course_resource r ON r.id = rp.resource_id
          JOIN course_module m ON m.id = r.module_id
          WHERE rp.enrollment_id = :enrollmentId
            AND m.version_id = :versionId
            AND (:requireAll = true OR r.required_for_completion = true)
          """,
      nativeQuery = true)
  long countCompletedForCompletionByVersionId(
      UUID enrollmentId, UUID versionId, boolean requireAll);

  interface ResourceProjection {

    UUID getOrganizationId();

    UUID getVersionId();

    String getStatus();

    String getKind();
  }

  @Query(
      """
      select path.organizationId as organizationId, version.id as versionId,
             version.status as status, resource.kind as kind
      from CourseResourceEntity resource, CourseModuleEntity module,
           CourseVersionEntity version, CourseEntity path
      where resource.id = :resourceId and resource.moduleId = module.id
        and module.versionId = version.id and version.courseId = path.id
      """)
  Optional<ResourceProjection> findResourceContext(UUID resourceId);
}

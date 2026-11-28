package com.skillproof.backend.organization.infrastructure;

import com.skillproof.backend.organization.application.AuthorizationQuery;
import com.skillproof.backend.organization.domain.CoursePermission;
import com.skillproof.backend.organization.domain.OrganizationAuthority;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class OrganizationAuthorizationJdbcAdapter implements AuthorizationQuery {
  private final JdbcTemplate jdbc;
  public OrganizationAuthorizationJdbcAdapter(JdbcTemplate jdbc) { this.jdbc = jdbc; }

  @Override
  public boolean hasOrganizationAuthority(UUID actorId, UUID organizationId, OrganizationAuthority authority) {
    return exists(
        "select exists(select 1 from organization o where o.id=? and o.owner_user_id=?) "
            + "or exists(select 1 from organization_membership m "
            + "join organization_authority_grant g on g.membership_id=m.id "
            + "where m.organization_id=? and m.user_id=? and m.status='ACTIVE' "
            + "and g.authority=? and g.active=true)",
        organizationId, actorId, organizationId, actorId, authority.name());
  }

  @Override
  public boolean hasCoursePermission(UUID actorId, UUID courseId, CoursePermission permission) {
    return exists(
        "select exists(select 1 from course c join organization o on o.id=c.organization_id "
            + "where c.id=? and o.owner_user_id=?) or exists(select 1 from course c "
            + "join organization_course_permission p on p.course_id=c.id "
            + "and p.organization_id=c.organization_id and p.permission=? and p.active=true "
            + "join organization_membership m on m.id=p.membership_id "
            + "and m.organization_id=c.organization_id and m.user_id=? and m.status='ACTIVE' "
            + "where c.id=? and c.organization_id is not null)",
        courseId, actorId, permission.name(), actorId, courseId);
  }

  @Override
  public boolean hasCourseAnalyticsAccess(UUID actorId, UUID courseId) {
    return exists(
        "select exists(select 1 from course c join organization o on o.id=c.organization_id "
            + "where c.id=? and (o.owner_user_id=? or exists(select 1 "
            + "from organization_membership m join organization_authority_grant g "
            + "on g.membership_id=m.id where m.organization_id=o.id and m.user_id=? "
            + "and m.status='ACTIVE' and g.authority='VIEW_ANALYTICS' and g.active=true)))",
        courseId, actorId, actorId);
  }

  @Override
  public boolean isCourseAuthor(UUID actorId, UUID courseId) {
    return exists(
        "select exists(select 1 from course c where c.id=? and c.created_by_user_id=? "
            + "and (c.organization_id is null or exists(select 1 from organization_membership m "
            + "where m.organization_id=c.organization_id and m.user_id=? and m.status='ACTIVE')))",
        courseId, actorId, actorId);
  }

  @Override
  public boolean isActiveMember(UUID actorId, UUID organizationId) {
    return exists(
        "select exists(select 1 from organization_membership "
            + "where user_id=? and organization_id=? and status='ACTIVE')", actorId, organizationId);
  }

  private boolean exists(String sql, Object... parameters) {
    return Boolean.TRUE.equals(jdbc.queryForObject(sql, Boolean.class, parameters));
  }
}

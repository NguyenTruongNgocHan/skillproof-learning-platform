package com.skillproof.backend.operations.application;

import com.skillproof.backend.common.domain.BusinessException;
import com.skillproof.backend.identity.domain.AuthenticatedActor;
import com.skillproof.backend.organization.application.PermissionService;
import com.skillproof.backend.operations.infrastructure.AnalyticsJdbcRepository;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;

@Service
public class AnalyticsService {
  private final AnalyticsJdbcRepository repo;private final PermissionService permissions;
  public AnalyticsService(AnalyticsJdbcRepository repo,PermissionService permissions){this.repo=repo;this.permissions=permissions;}
  public Map<String,Object> overview(AuthenticatedActor actor){permissions.requireAdmin(actor);return repo.systemOverview();}
  public Map<String,Object> activity(AuthenticatedActor actor){permissions.requireAdmin(actor);return repo.recentActivity();}
  public Map<String,Object> course(AuthenticatedActor actor,UUID course){permissions.requireCourseAnalytics(actor,course);try{return repo.course(course);}catch(org.springframework.dao.EmptyResultDataAccessException e){throw BusinessException.notFound("COURSE_NOT_FOUND","Course does not exist");}}
}

package com.skillproof.backend.discovery.application;

import com.skillproof.backend.common.domain.BusinessException;
import com.skillproof.backend.discovery.infrastructure.TalentJdbcRepository;
import com.skillproof.backend.identity.domain.AuthenticatedActor;
import com.skillproof.backend.identity.domain.UserRole;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Privacy-aware talent discovery queries; never returns email or private profiles. */
@Service
public class TalentDirectoryService {
  private final TalentJdbcRepository repository;
  public TalentDirectoryService(TalentJdbcRepository repository) { this.repository = repository; }

  @Transactional(readOnly = true)
  public List<Map<String, Object>> search(AuthenticatedActor actor, String query, UUID skillId, int limit, int offset) {
    boolean organizationViewer = actor.role() == UserRole.ORGANIZER || actor.role() == UserRole.ADMIN;
    return repository.directory(query == null || query.isBlank() ? null : query.trim(), skillId, organizationViewer,
        Math.max(1, Math.min(limit, 50)), Math.max(0, Math.min(offset, 100000)));
  }

  @Transactional(readOnly = true)
  public Map<String, Object> profile(AuthenticatedActor actor, UUID userId) {
    boolean organizationViewer = actor.role() == UserRole.ORGANIZER || actor.role() == UserRole.ADMIN;
    Map<String, Object> profile;
    try { profile = repository.publicProfile(userId, organizationViewer); }
    catch (org.springframework.dao.EmptyResultDataAccessException ex) {
      throw BusinessException.notFound("TALENT_PROFILE_NOT_FOUND", "Talent profile is not publicly discoverable");
    }
    Map<String, Object> result = new LinkedHashMap<>();
    result.put("userId", profile.get("user_id")); result.put("displayName", profile.get("display_name"));
    result.put("headline", profile.get("headline")); result.put("bio", profile.get("bio")); result.put("summary", profile.get("summary"));
    if (Boolean.TRUE.equals(profile.get("show_skills"))) result.put("skills", repository.publicSkills(userId));
    if (Boolean.TRUE.equals(profile.get("show_courses"))) result.put("courses", repository.publicCourses(userId));
    if (Boolean.TRUE.equals(profile.get("show_certificates"))) result.put("certificates", repository.publicCertificates(userId));
    if (Boolean.TRUE.equals(profile.get("show_battle"))) result.put("battle", repository.publicBattleSummary(userId));
    return result;
  }
}

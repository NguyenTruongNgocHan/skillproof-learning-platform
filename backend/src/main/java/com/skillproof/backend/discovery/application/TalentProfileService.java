package com.skillproof.backend.discovery.application;

import com.skillproof.backend.common.domain.BusinessException;
import com.skillproof.backend.discovery.infrastructure.TalentJdbcRepository;
import com.skillproof.backend.discovery.infrastructure.TalentJdbcRepository.SkillInput;
import com.skillproof.backend.identity.domain.AuthenticatedActor;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Learner-owned talent profile editing and supporting profile records. */
@Service
public class TalentProfileService {
  private static final List<String> VISIBILITY = List.of("PRIVATE", "DISCOVERABLE", "PUBLIC");
  private static final List<String> PROFICIENCY = List.of("BEGINNER", "INTERMEDIATE", "ADVANCED", "EXPERT");
  private final TalentJdbcRepository repository;
  public TalentProfileService(TalentJdbcRepository repository) { this.repository = repository; }

  @Transactional(readOnly = true) public Map<String, Object> me(AuthenticatedActor actor) { return repository.ownProfile(actor.userId()); }
  @Transactional(readOnly = true) public List<Map<String, Object>> skills(AuthenticatedActor actor) { return repository.ownSkills(actor.userId()); }
  @Transactional(readOnly = true) public List<Map<String, Object>> experiences(AuthenticatedActor actor) { return repository.ownExperiences(actor.userId()); }
  @Transactional(readOnly = true) public List<Map<String, Object>> education(AuthenticatedActor actor) { return repository.ownEducation(actor.userId()); }

  @Transactional
  public Map<String, Object> update(AuthenticatedActor actor, Map<String, Object> body) {
    String visibility = text(body.get("visibility"), "visibility", 16);
    if (!VISIBILITY.contains(visibility)) throw BusinessException.badRequest("INVALID_PROFILE_VISIBILITY", "Unsupported profile visibility");
    repository.saveProfile(actor.userId(), nullableText(body.get("headline"), 160), nullableText(body.get("bio"), 2000),
        visibility, nullableText(body.get("summary"), 2000), bool(body, "showCourses"), bool(body, "showSkills"),
        bool(body, "showCertificates"), bool(body, "showBattle"), bool(body, "allowOrganizationContact"));
    return repository.ownProfile(actor.userId());
  }

  @Transactional
  public void replaceSkills(AuthenticatedActor actor, Object raw) {
    if (!(raw instanceof List<?> rows)) throw BusinessException.badRequest("SKILLS_REQUIRED", "skills must be an array");
    List<SkillInput> inputs = new ArrayList<>();
    HashSet<UUID> seen = new HashSet<>();
    for (Object item : rows) {
      if (!(item instanceof Map<?, ?> row)) throw BusinessException.badRequest("INVALID_SKILL", "Each skill must be an object");
      UUID skillId = uuid(row.get("skillId"));
      if (!seen.add(skillId)) throw BusinessException.badRequest("DUPLICATE_SKILL", "A skill may appear only once");
      if (!repository.activeSkill(skillId)) throw BusinessException.badRequest("SKILL_NOT_ACTIVE", "Skill does not exist or is inactive");
      Object rawLevel = row.get("proficiency");
      String level = rawLevel == null ? null : text(rawLevel, "proficiency", 20);
      if (level != null && !PROFICIENCY.contains(level)) throw BusinessException.badRequest("INVALID_PROFICIENCY", "Unsupported proficiency level");
      inputs.add(new SkillInput(skillId, level));
    }
    repository.ownProfile(actor.userId());
    repository.replaceSkills(actor.userId(), inputs);
  }

  @Transactional public UUID addExperience(AuthenticatedActor actor, Map<String, Object> body) {
    Map<String, Object> values = new java.util.LinkedHashMap<>();
    values.put("title", text(body.get("title"), "title", 180));
    values.put("organizationName", nullableText(body.get("organizationName"), 180));
    values.put("startedOn", date(body.get("startedOn"))); values.put("endedOn", date(body.get("endedOn")));
    values.put("description", nullableText(body.get("description"), 10000));
    return repository.addExperience(actor.userId(), values);
  }
  @Transactional public UUID addEducation(AuthenticatedActor actor, Map<String, Object> body) {
    Map<String, Object> values = new java.util.LinkedHashMap<>();
    values.put("institution", text(body.get("institution"), "institution", 180));
    values.put("qualification", nullableText(body.get("qualification"), 180));
    values.put("startedOn", date(body.get("startedOn"))); values.put("endedOn", date(body.get("endedOn")));
    return repository.addEducation(actor.userId(), values);
  }
  @Transactional public void deleteExperience(AuthenticatedActor actor, UUID id) {
    if (repository.deleteExperience(actor.userId(), id) != 1) throw BusinessException.notFound("EXPERIENCE_NOT_FOUND", "Experience does not exist");
  }
  @Transactional public void deleteEducation(AuthenticatedActor actor, UUID id) {
    if (repository.deleteEducation(actor.userId(), id) != 1) throw BusinessException.notFound("EDUCATION_NOT_FOUND", "Education does not exist");
  }

  private boolean bool(Map<String, Object> body, String key) {
    Object value = body.get(key); if (value == null) return false;
    if (value instanceof Boolean flag) return flag;
    throw BusinessException.badRequest("INVALID_" + key.toUpperCase(), key + " must be boolean");
  }
  private String text(Object value, String field, int max) {
    if (value == null || String.valueOf(value).isBlank() || String.valueOf(value).length() > max)
      throw BusinessException.badRequest("INVALID_" + field.toUpperCase(), field + " is required and has a maximum length of " + max);
    return String.valueOf(value).trim();
  }
  private String nullableText(Object value, int max) {
    if (value == null) return null;
    String result = String.valueOf(value).trim();
    if (result.length() > max) throw BusinessException.badRequest("FIELD_TOO_LONG", "A profile field exceeds its maximum length");
    return result.isEmpty() ? null : result;
  }
  private LocalDate date(Object value) {
    if (value == null || String.valueOf(value).isBlank()) return null;
    try { return LocalDate.parse(String.valueOf(value)); }
    catch (Exception ex) { throw BusinessException.badRequest("INVALID_DATE", "Dates must use YYYY-MM-DD format"); }
  }
  private UUID uuid(Object value) {
    try { return UUID.fromString(String.valueOf(value)); }
    catch (Exception ex) { throw BusinessException.badRequest("INVALID_UUID", "A valid UUID is required"); }
  }
}

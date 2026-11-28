package com.skillproof.backend.course.application;

import com.skillproof.backend.common.application.RequestValues;
import com.skillproof.backend.common.domain.BusinessException;
import com.skillproof.backend.course.infrastructure.CourseJdbcRepository;
import com.skillproof.backend.course.domain.CourseOrderValidator;
import com.skillproof.backend.course.domain.CourseSkillAssignment;
import com.skillproof.backend.course.api.model.CourseSkillsRequest;
import com.skillproof.backend.identity.domain.AuthenticatedActor;
import com.skillproof.backend.organization.application.PermissionService;
import com.skillproof.backend.organization.domain.CoursePermission;
import com.skillproof.backend.organization.domain.OrganizationAuthority;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Course and lesson authoring use cases. Review, catalog, and enrollment live in separate services. */
@Service
public class CourseAuthoringService {
  private final CourseJdbcRepository repository;
  private final PermissionService permissions;
  private final LessonContentInitializer lessonContent;

  public CourseAuthoringService(CourseJdbcRepository repository, PermissionService permissions,
      LessonContentInitializer lessonContent) {
    this.repository = repository;
    this.permissions = permissions;
    this.lessonContent = lessonContent;
  }

  @Transactional
  public Map<String, Object> create(AuthenticatedActor actor, Map<String, Object> body) {
    UUID organizationId = RequestValues.uuid(body, "organizationId", false);
    if (organizationId != null) {
      permissions.requireOrganizationAuthority(actor, organizationId, OrganizationAuthority.MANAGE_CONTENT);
    }
    String slug = normalizeSlug(RequestValues.requiredText(body, "slug", 120));
    UUID courseId = repository.createCourse(organizationId, actor.userId(), slug);
    UUID cover = RequestValues.uuid(body, "coverMediaAssetId", false);
    validateCover(cover, actor);
    UUID versionId = createVersionRecord(courseId, body, cover);
    return Map.of("courseId", courseId, "courseVersionId", versionId, "status", "DRAFT");
  }

  @Transactional
  public void updateCourse(AuthenticatedActor actor, UUID courseId, Map<String,Object> body) {
    permissions.requireCoursePermission(actor, courseId, CoursePermission.EDIT);
    String status = repository.courseStatusForUpdate(courseId);
    if ("ARCHIVED".equals(status)) {
      throw BusinessException.conflict("COURSE_ARCHIVED", "Archived courses cannot be edited");
    }
    String slug = normalizeSlug(RequestValues.requiredText(body, "slug", 120));
    if (repository.slugInUse(slug, courseId)) {
      throw BusinessException.conflict("COURSE_SLUG_IN_USE", "Another course already uses this slug");
    }
    try {
      if (repository.updateCourseSlug(courseId, slug) != 1) {
        throw BusinessException.conflict("COURSE_ARCHIVED", "Archived courses cannot be edited");
      }
    } catch (org.springframework.dao.DataIntegrityViolationException exception) {
      throw BusinessException.conflict("COURSE_SLUG_IN_USE", "Another course already uses this slug");
    }
  }

  @Transactional
  public List<Map<String,Object>> replaceVersionSkills(AuthenticatedActor actor, UUID versionId,
      CourseSkillsRequest request) {
    Map<String,Object> version = repository.getVersion(versionId);
    permissions.requireCoursePermission(actor, (UUID) version.get("course_id"), CoursePermission.EDIT);
    repository.ensureEditableVersion(versionId);
    List<CourseSkillsRequest.Item> supplied = request.skills() == null ? List.of() : request.skills();
    if (supplied.size() > 50) throw BusinessException.badRequest("TOO_MANY_COURSE_SKILLS", "A course version may have at most 50 skills");
    java.util.Set<UUID> uniqueIds = new java.util.HashSet<>();
    List<CourseSkillAssignment> assignments = new java.util.ArrayList<>();
    for (CourseSkillsRequest.Item item : supplied) {
      if (item == null || item.skillId() == null || !uniqueIds.add(item.skillId())) {
        throw BusinessException.badRequest("INVALID_COURSE_SKILLS", "Each course skill must be unique and include a skillId");
      }
      java.math.BigDecimal weight = item.weight() == null ? java.math.BigDecimal.ONE : item.weight();
      if (weight.compareTo(new java.math.BigDecimal("0.01")) < 0 || weight.compareTo(new java.math.BigDecimal("100.00")) > 0 || weight.scale() > 2) {
        throw BusinessException.badRequest("INVALID_COURSE_SKILL_WEIGHT", "Skill weight must be between 0.01 and 100.00 with at most two decimals");
      }
      assignments.add(new CourseSkillAssignment(item.skillId(), weight));
    }
    if (!repository.allActiveSkillsExist(assignments.stream().map(CourseSkillAssignment::skillId).toList())) {
      throw BusinessException.badRequest("COURSE_SKILL_NOT_FOUND", "Every course skill must reference an active skill");
    }
    repository.replaceVersionSkills(versionId, assignments);
    return repository.versionSkills(versionId);
  }

  @Transactional(readOnly = true)
  public List<Map<String,Object>> versionSkills(AuthenticatedActor actor, UUID versionId) {
    Map<String,Object> version = repository.getVersion(versionId);
    permissions.requireCoursePermission(actor, (UUID) version.get("course_id"), CoursePermission.EDIT);
    return repository.versionSkills(versionId);
  }

  @Transactional
  public void archiveCourse(AuthenticatedActor actor, UUID courseId) {
    permissions.requireCoursePermission(actor, courseId, CoursePermission.EDIT);
    String status = repository.courseStatusForUpdate(courseId);
    if ("ARCHIVED".equals(status)) return;
    if (!List.of("DRAFT", "PUBLISHED", "REJECTED").contains(status)) {
      throw BusinessException.conflict("COURSE_STATUS_LOCKED", "A course under review cannot be archived");
    }
    if (repository.archiveCourse(courseId) != 1) {
      throw BusinessException.conflict("COURSE_STATUS_CHANGED", "Course status changed; reload and retry");
    }
  }

  @Transactional
  public Map<String, Object> createVersion(AuthenticatedActor actor, UUID courseId, Map<String, Object> body) {
    permissions.requireCoursePermission(actor, courseId, CoursePermission.EDIT);
    UUID cover = RequestValues.uuid(body, "coverMediaAssetId", false);
    validateCover(cover, actor);
    UUID versionId = createVersionRecord(courseId, body, cover);
    return Map.of("courseVersionId", versionId, "status", "DRAFT");
  }

  @Transactional
  public UUID createModule(AuthenticatedActor actor, UUID versionId, Map<String, Object> body) {
    Map<String, Object> version = repository.getVersion(versionId);
    permissions.requireCoursePermission(actor, (UUID) version.get("course_id"), CoursePermission.EDIT);
    repository.ensureEditableVersion(versionId);
    return repository.createModule(versionId,
        (int) RequestValues.longValue(body, "position", 1, 1, Integer.MAX_VALUE),
        RequestValues.requiredText(body, "title", 200),
        RequestValues.optionalText(body, "description", 10000));
  }

  @Transactional
  public Map<String, Object> createLesson(AuthenticatedActor actor, UUID moduleId, Map<String, Object> body) {
    UUID initialResource = RequestValues.uuid(body, "libraryResourceId", false);
    String initialLabel = RequestValues.optionalText(body, "resourceLabel", 200);
    boolean hasQuiz = body.get("initialQuiz") != null;
    boolean hasAssignment = body.get("initialAssignment") != null;
    if (initialResource == null && initialLabel == null && !hasQuiz && !hasAssignment) {
      throw BusinessException.badRequest("LESSON_CONTENT_REQUIRED", "Provide an initial resource, quiz, or assignment");
    }
    if (initialResource != null && !repository.usableLibraryResource(initialResource, actor.userId())) {
      throw BusinessException.forbidden("RESOURCE_NOT_USABLE", "Lesson resources must be published and public or authored by you");
    }
    UUID versionId = (UUID) repository.getVersionByModule(moduleId).get("course_version_id");
    UUID courseId = (UUID) repository.getVersion(versionId).get("course_id");
    permissions.requireCoursePermission(actor, courseId, CoursePermission.EDIT);
    repository.ensureEditableVersion(versionId);
    UUID lessonId = repository.createLesson(moduleId,
        (int) RequestValues.longValue(body, "position", 1, 1, Integer.MAX_VALUE),
        RequestValues.requiredText(body, "title", 200), RequestValues.optionalText(body, "body", 100000),
        RequestValues.bool(body, "requiredForCompletion", true), initialResource, initialLabel);
    Map<String, Object> result = new LinkedHashMap<>();
    result.put("id", lessonId);
    result.putAll(lessonContent.initialize(actor, lessonId, versionId, body));
    return result;
  }

  @Transactional
  public void addResource(AuthenticatedActor actor, UUID lessonId, Map<String, Object> body) {
    Map<String, Object> context = repository.getLessonContext(lessonId);
    permissions.requireCoursePermission(actor, (UUID) context.get("course_id"), CoursePermission.EDIT);
    repository.ensureEditableVersion((UUID) context.get("course_version_id"));
    UUID resourceId = RequestValues.uuid(body, "libraryResourceId", false);
    if (resourceId != null && !repository.usableLibraryResource(resourceId, actor.userId())) {
      throw BusinessException.forbidden("RESOURCE_NOT_USABLE", "Lesson resources must be published and public or authored by you");
    }
    repository.addLessonResource(lessonId, resourceId, RequestValues.optionalText(body, "resourceLabel", 200),
        (int) RequestValues.longValue(body, "position", 1, 1, Integer.MAX_VALUE),
        RequestValues.bool(body, "requiredForCompletion", true));
  }

  @Transactional(readOnly = true)
  public List<Map<String,Object>> myCourses(AuthenticatedActor actor) {
    return repository.authoringCourses(actor.userId(), actor.role() == com.skillproof.backend.identity.domain.UserRole.ADMIN);
  }

  @Transactional(readOnly = true)
  public Map<String,Object> authoringDetail(AuthenticatedActor actor, UUID courseId) {
    permissions.requireCoursePermission(actor, courseId, CoursePermission.EDIT);
    Map<String,Object> result = new LinkedHashMap<>();
    result.put("course", repository.authoringCourse(courseId));
    result.put("versions",repository.authoringVersions(courseId));
    Map<String,Object> structure=new LinkedHashMap<>();
    structure.put("modules",repository.authoringModules(courseId));
    structure.put("courseVersionSkills", repository.authoringVersions(courseId).stream()
        .flatMap(v -> repository.versionSkills((UUID) v.get("id")).stream()).toList());
    structure.put("lessons",repository.authoringLessons(courseId));
    structure.put("lessonResources",repository.authoringResources(courseId));
    structure.put("lessonQuizzes",repository.authoringLessonQuizzes(courseId));
    structure.put("lessonQuizQuestions",repository.authoringLessonQuizQuestions(courseId));
    structure.put("questionOptions",repository.authoringQuestionOptions(courseId));
    structure.put("assignments",repository.authoringAssignments(courseId));
    structure.put("assignmentRubricCriteria",repository.authoringAssignmentRubric(courseId));
    result.put("structure",structure);
    return result;
  }

  @Transactional
  public void updateVersion(AuthenticatedActor actor, UUID versionId, Map<String,Object> body) {
    Map<String,Object> version = repository.getVersion(versionId);
    permissions.requireCoursePermission(actor, (UUID) version.get("course_id"), CoursePermission.EDIT);
    repository.ensureEditableVersion(versionId);
    String title = body.containsKey("title") ? RequestValues.requiredText(body,"title",200) : String.valueOf(version.get("title"));
    String summary = body.containsKey("summary") ? RequestValues.optionalText(body,"summary",2000) : (String) version.get("summary");
    String description = body.containsKey("description") ? RequestValues.optionalText(body,"description",100000) : (String) version.get("description");
    UUID cover = body.containsKey("coverMediaAssetId") ? RequestValues.uuid(body,"coverMediaAssetId",false) : (UUID) version.get("cover_media_asset_id");
    if (body.containsKey("coverMediaAssetId")) validateCover(cover,actor);
    Integer learningDays = optionalPositiveInt(body,"learningDurationDays",version.get("learning_duration_days"));
    Integer certificationDays = optionalPositiveInt(body,"certificationDeadlineDays",version.get("certification_deadline_days"));
    int completionPercent = (int) RequestValues.longValue(body,"completionMinLessonPercent",((Number)version.get("completion_min_lesson_percent")).longValue(),0,100);
    boolean certificateEnabled = RequestValues.bool(body,"certificateEnabled",(Boolean)version.get("certificate_enabled"));
    long price = RequestValues.longValue(body,"priceMinor",((Number)version.get("price_minor")).longValue(),0,Long.MAX_VALUE);
    String currency = body.containsKey("currency") ? currency(body) : String.valueOf(version.get("currency")).trim();
    repository.updateVersion(versionId,title,summary,description,cover,learningDays,certificationDays,completionPercent,certificateEnabled,price,currency);
  }

  @Transactional
  public void deleteDraftVersion(AuthenticatedActor actor,UUID versionId) {
    Map<String,Object> version=repository.getVersion(versionId);
    permissions.requireCoursePermission(actor,(UUID)version.get("course_id"),CoursePermission.EDIT);
    repository.ensureEditableVersion(versionId);
    repository.deleteDraftVersion(versionId);
  }

  @Transactional
  public void updateModule(AuthenticatedActor actor,UUID moduleId,Map<String,Object> body) {
    Map<String,Object> context=repository.getModuleContext(moduleId);
    permissions.requireCoursePermission(actor,(UUID)context.get("course_id"),CoursePermission.EDIT);
    repository.ensureEditableVersion((UUID)context.get("course_version_id"));
    repository.updateModule(moduleId,RequestValues.requiredText(body,"title",200),RequestValues.optionalText(body,"description",10000));
  }

  @Transactional
  public void deleteModule(AuthenticatedActor actor,UUID moduleId) {
    Map<String,Object> context=repository.getModuleContext(moduleId);
    permissions.requireCoursePermission(actor,(UUID)context.get("course_id"),CoursePermission.EDIT);
    repository.ensureEditableVersion((UUID)context.get("course_version_id"));
    repository.deleteModule(moduleId);
  }

  @Transactional
  public void updateLesson(AuthenticatedActor actor,UUID lessonId,Map<String,Object> body) {
    Map<String,Object> context=repository.getLessonContext(lessonId);
    permissions.requireCoursePermission(actor,(UUID)context.get("course_id"),CoursePermission.EDIT);
    repository.ensureEditableVersion((UUID)context.get("course_version_id"));
    repository.updateLesson(lessonId,RequestValues.requiredText(body,"title",200),RequestValues.optionalText(body,"body",100000),RequestValues.bool(body,"requiredForCompletion",true));
  }

  @Transactional
  public void deleteLesson(AuthenticatedActor actor,UUID lessonId) {
    Map<String,Object> context=repository.getLessonContext(lessonId);
    permissions.requireCoursePermission(actor,(UUID)context.get("course_id"),CoursePermission.EDIT);
    repository.ensureEditableVersion((UUID)context.get("course_version_id"));
    repository.deleteLesson(lessonId);
  }

  @Transactional
  public void updateLessonResource(AuthenticatedActor actor,UUID resourceLinkId,Map<String,Object> body) {
    Map<String,Object> context=repository.getLessonResourceContext(resourceLinkId);
    permissions.requireCoursePermission(actor,(UUID)context.get("course_id"),CoursePermission.EDIT);
    repository.ensureEditableVersion((UUID)context.get("course_version_id"));
    UUID resourceId=body.containsKey("libraryResourceId")?RequestValues.uuid(body,"libraryResourceId",false):(UUID)context.get("library_resource_id");
    String label=body.containsKey("resourceLabel")?RequestValues.optionalText(body,"resourceLabel",200):(String)context.get("resource_label");
    if(resourceId==null&&label==null)throw BusinessException.badRequest("LESSON_RESOURCE_REQUIRED","Provide a libraryResourceId or resourceLabel");
    if(resourceId!=null&&!repository.usableLibraryResource(resourceId,actor.userId()))throw BusinessException.forbidden("RESOURCE_NOT_USABLE","Lesson resources must be published and public or authored by you");
    boolean required=RequestValues.bool(body,"requiredForCompletion",(Boolean)context.get("required_for_completion"));
    repository.updateLessonResource(resourceLinkId,resourceId,label,required);
  }

  @Transactional
  public void deleteLessonResource(AuthenticatedActor actor,UUID resourceLinkId) {
    Map<String,Object> context=repository.getLessonResourceContext(resourceLinkId);
    permissions.requireCoursePermission(actor,(UUID)context.get("course_id"),CoursePermission.EDIT);
    repository.ensureEditableVersion((UUID)context.get("course_version_id"));
    if(!repository.lessonHasOtherContent((UUID)context.get("lesson_id"),resourceLinkId))
      throw BusinessException.conflict("LESSON_CONTENT_REQUIRED","A lesson must retain at least one resource, quiz, or assignment");
    repository.deleteLessonResource(resourceLinkId);
  }

  @Transactional
  public void reorderModules(AuthenticatedActor actor, UUID versionId, List<UUID> orderedIds) {
    Map<String,Object> version=repository.getVersion(versionId);
    permissions.requireCoursePermission(actor,(UUID)version.get("course_id"),CoursePermission.EDIT);
    repository.ensureEditableVersion(versionId);
    requireExactOrder(repository.moduleIds(versionId),orderedIds,"moduleIds");
    repository.reorderModules(versionId,orderedIds);
  }

  @Transactional
  public void reorderLessons(AuthenticatedActor actor, UUID moduleId, List<UUID> orderedIds) {
    Map<String,Object> context=repository.getModuleContext(moduleId);
    permissions.requireCoursePermission(actor,(UUID)context.get("course_id"),CoursePermission.EDIT);
    repository.ensureEditableVersion((UUID)context.get("course_version_id"));
    requireExactOrder(repository.lessonIds(moduleId),orderedIds,"lessonIds");
    repository.reorderLessons(moduleId,orderedIds);
  }

  @Transactional
  public void reorderLessonResources(AuthenticatedActor actor, UUID lessonId, List<UUID> orderedIds) {
    Map<String,Object> context=repository.getLessonContext(lessonId);
    permissions.requireCoursePermission(actor,(UUID)context.get("course_id"),CoursePermission.EDIT);
    repository.ensureEditableVersion((UUID)context.get("course_version_id"));
    requireExactOrder(repository.resourceLinkIds(lessonId),orderedIds,"resourceLinkIds");
    repository.reorderLessonResources(lessonId,orderedIds);
  }

  private void requireExactOrder(List<UUID> existing,List<UUID> requested,String field) {
    CourseOrderValidator.requireExactPermutation(existing,requested,field);
  }

  private Integer optionalPositiveInt(Map<String,Object> body,String key,Object oldValue) {
    if(!body.containsKey(key))return oldValue==null?null:((Number)oldValue).intValue();
    if(body.get(key)==null)return null;
    return (int)RequestValues.longValue(body,key,0,1,Integer.MAX_VALUE);
  }

  private String normalizeSlug(String raw) {
    String slug = raw.trim().toLowerCase(java.util.Locale.ROOT);
    if (!slug.matches("[a-z0-9]+(?:-[a-z0-9]+)*")) {
      throw BusinessException.badRequest("INVALID_COURSE_SLUG",
          "Slug must contain lowercase letters, numbers, and single hyphens");
    }
    return slug;
  }

  private UUID createVersionRecord(UUID courseId, Map<String, Object> body, UUID cover) {
    return repository.createVersion(courseId, RequestValues.requiredText(body, "title", 200),
        RequestValues.optionalText(body, "summary", 2000), RequestValues.optionalText(body, "description", 100000), cover,
        intOrNull(body, "learningDurationDays"), intOrNull(body, "certificationDeadlineDays"),
        (int) RequestValues.longValue(body, "completionMinLessonPercent", 100, 0, 100),
        RequestValues.bool(body, "certificateEnabled", false), RequestValues.longValue(body, "priceMinor", 0, 0, Long.MAX_VALUE),
        currency(body));
  }

  private void validateCover(UUID cover, AuthenticatedActor actor) {
    if (cover != null && !repository.usableImage(cover, actor.userId())) {
      throw BusinessException.forbidden("MEDIA_NOT_USABLE", "Course cover must be owned by you or public and available");
    }
  }

  private Integer intOrNull(Map<String, Object> body, String key) {
    long value = RequestValues.longValue(body, key, -1, 1, Integer.MAX_VALUE);
    return value == -1 ? null : (int) value;
  }

  private String currency(Map<String, Object> body) {
    String raw = RequestValues.optionalText(body, "currency", 3);
    String value = raw == null ? "VND" : raw.toUpperCase(java.util.Locale.ROOT);
    if (!value.matches("[A-Z]{3}")) throw BusinessException.badRequest("INVALID_CURRENCY", "currency must be a three-letter code");
    return value;
  }
}

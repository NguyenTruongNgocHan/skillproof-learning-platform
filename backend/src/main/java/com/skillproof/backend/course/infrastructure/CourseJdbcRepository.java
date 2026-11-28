package com.skillproof.backend.course.infrastructure;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class CourseJdbcRepository {
  private final JdbcTemplate jdbc;
  public CourseJdbcRepository(JdbcTemplate jdbc) { this.jdbc = jdbc; }

  public UUID createCourse(UUID organizationId, UUID authorId, String slug) {
    return jdbc.queryForObject("insert into course(organization_id,created_by_user_id,slug) values(?,?,?) returning id", UUID.class, organizationId, authorId, slug);
  }
  public String courseStatusForUpdate(UUID courseId) {
    List<String> statuses = jdbc.query("select status from course where id=? for update",
        (rs, row) -> rs.getString(1), courseId);
    if (statuses.isEmpty()) throw com.skillproof.backend.common.domain.BusinessException.notFound(
        "COURSE_NOT_FOUND", "Course was not found");
    return statuses.getFirst();
  }
  public boolean slugInUse(String slug, UUID excludingCourseId) {
    return Boolean.TRUE.equals(jdbc.queryForObject(
        "select exists(select 1 from course where lower(slug)=lower(?) and id<>?)",
        Boolean.class, slug, excludingCourseId));
  }
  public int updateCourseSlug(UUID courseId, String slug) {
    return jdbc.update("update course set slug=?,updated_at=now() where id=? and status<>'ARCHIVED'",
        slug, courseId);
  }
  public int archiveCourse(UUID courseId) {
    return jdbc.update("update course set status='ARCHIVED',updated_at=now() where id=? and status in('DRAFT','PUBLISHED','REJECTED')",
        courseId);
  }
  public UUID createVersion(UUID courseId, String title, String summary, String description, UUID coverId,
      Integer learningDays, Integer certificationDays, int minLessonPercent, boolean certificateEnabled, long priceMinor, String currency) {
    jdbc.queryForObject("select id from course where id=? for update", UUID.class, courseId);
    Integer version = jdbc.queryForObject("select coalesce(max(version_no),0)+1 from course_version where course_id=?", Integer.class, courseId);
    return jdbc.queryForObject("insert into course_version(course_id,version_no,title,summary,description,cover_media_asset_id,learning_duration_days,certification_deadline_days,completion_min_lesson_percent,certificate_enabled,price_minor,currency) values(?,?,?,?,?,?,?,?,?,?,?,?) returning id",
        UUID.class, courseId, version, title, summary, description, coverId, learningDays, certificationDays, minLessonPercent, certificateEnabled, priceMinor, currency);
  }
  public boolean usableLibraryResource(UUID resource,UUID user){return Boolean.TRUE.equals(jdbc.queryForObject("select exists(select 1 from library_resource where id=? and status='PUBLISHED' and (visibility='PUBLIC' or created_by_user_id=?))",Boolean.class,resource,user));}
  public boolean usableMedia(UUID media,UUID user){return Boolean.TRUE.equals(jdbc.queryForObject("select exists(select 1 from media_asset a join media_storage_object o on o.id=a.storage_object_id and o.status='AVAILABLE' where a.id=? and (a.uploaded_by_user_id=? or a.visibility='PUBLIC'))",Boolean.class,media,user));}
  public boolean usableImage(UUID media,UUID user){return Boolean.TRUE.equals(jdbc.queryForObject("select exists(select 1 from media_asset a join media_storage_object o on o.id=a.storage_object_id and o.status='AVAILABLE' where a.id=? and a.media_type='IMAGE' and (a.uploaded_by_user_id=? or a.visibility='PUBLIC'))",Boolean.class,media,user));}
  public Map<String,Object> getVersion(UUID versionId) {
    return jdbc.queryForMap("select v.*,c.organization_id,c.created_by_user_id,c.slug,c.status as course_status from course_version v join course c on c.id=v.course_id where v.id=?", versionId);
  }
  public List<Map<String,Object>> versionSkills(UUID versionId) {
    return jdbc.queryForList("select cvs.course_version_id,cvs.skill_id,c.code skill_code,c.name skill_name,cvs.weight from course_version_skill cvs join skill c on c.id=cvs.skill_id where cvs.course_version_id=? order by c.name", versionId);
  }
  public boolean allActiveSkillsExist(List<UUID> skillIds) {
    if (skillIds.isEmpty()) return true;
    String placeholders = String.join(",", java.util.Collections.nCopies(skillIds.size(), "?"));
    Integer count = jdbc.queryForObject("select count(*) from skill where active=true and id in (" + placeholders + ")", Integer.class, skillIds.toArray());
    return count != null && count == skillIds.size();
  }
  public void replaceVersionSkills(UUID versionId, List<com.skillproof.backend.course.domain.CourseSkillAssignment> skills) {
    jdbc.update("delete from course_version_skill where course_version_id=?", versionId);
    for (var skill : skills) {
      jdbc.update("insert into course_version_skill(course_version_id,skill_id,weight) values(?,?,?)",
          versionId, skill.skillId(), skill.weight());
    }
  }
  public List<Map<String,Object>> reviewQueue(){return jdbc.queryForList("select v.id course_version_id,v.course_id,v.version_no,v.title,v.created_at,c.organization_id,c.created_by_user_id from course_version v join course c on c.id=v.course_id where v.status='PENDING_REVIEW' order by v.created_at");}
  public void ensureEditableVersion(UUID version){
    List<String> statuses=jdbc.query("select status from course_version where id=? for update",(rs,row)->rs.getString(1),version);
    if(statuses.isEmpty())throw com.skillproof.backend.common.domain.BusinessException.notFound("COURSE_VERSION_NOT_FOUND","Course version was not found");
    if(!"DRAFT".equals(statuses.getFirst()))throw com.skillproof.backend.common.domain.BusinessException.conflict("COURSE_VERSION_LOCKED","Only a draft course version can be changed");
  }
  public boolean hasPublishableStructure(UUID version){return Boolean.TRUE.equals(jdbc.queryForObject("select exists(select 1 from course_module m join course_lesson l on l.module_id=m.id where m.course_version_id=? ) and not exists(select 1 from lesson_quiz q join course_lesson l on l.id=q.lesson_id join course_module m on m.id=l.module_id where m.course_version_id=? and not exists(select 1 from lesson_quiz_question qq where qq.lesson_quiz_id=q.id))",Boolean.class,version,version));}
  public boolean canView(UUID version,UUID user){return Boolean.TRUE.equals(jdbc.queryForObject("select exists(select 1 from course_version v join course c on c.id=v.course_id where v.id=? and (v.status='PUBLISHED' or c.created_by_user_id=? or exists(select 1 from enrollment e where e.course_version_id=v.id and e.learner_id=?)))",Boolean.class,version,user,user));}
  public Map<String,Object> outlineHeader(UUID version){return jdbc.queryForMap("select v.*,c.id course_id,c.organization_id,c.slug,c.status course_status from course_version v join course c on c.id=v.course_id where v.id=?",version);}
  public List<Map<String,Object>> outlineItems(UUID version){return jdbc.queryForList("select m.id module_id,m.position module_position,m.title module_title,l.id lesson_id,l.position lesson_position,l.title lesson_title,l.body,l.required_for_completion,r.id resource_link_id,r.library_resource_id,r.position resource_position,r.resource_label,lr.resource_type,lr.title resource_title,q.id lesson_quiz_id,a.id assignment_id from course_module m left join course_lesson l on l.module_id=m.id left join course_lesson_resource r on r.lesson_id=l.id left join library_resource lr on lr.id=r.library_resource_id left join lesson_quiz q on q.lesson_id=l.id left join assignment a on a.lesson_id=l.id where m.course_version_id=? order by m.position,l.position,r.position",version);}
  public List<Map<String,Object>> listPublished(String term, int limit, int offset) {
    return jdbc.queryForList("select c.id course_id,c.slug,v.* from course c join course_version v on v.course_id=c.id where c.status='PUBLISHED' and v.status='PUBLISHED' and (? is null or v.title ilike '%'||?||'%') order by v.published_at desc nulls last limit ? offset ?", term, term, limit, offset);
  }
  public Map<String,Object> getVersionByModule(UUID moduleId) {
    return jdbc.queryForMap("select course_version_id from course_module where id=?", moduleId);
  }
  public Map<String,Object> getLessonContext(UUID lessonId) {
    return jdbc.queryForMap("select c.id course_id,m.course_version_id from course_lesson l join course_module m on m.id=l.module_id join course_version v on v.id=m.course_version_id join course c on c.id=v.course_id where l.id=?", lessonId);
  }
  public Map<String,Object> getModuleContext(UUID moduleId) {
    return jdbc.queryForMap("select m.id module_id,m.course_version_id,v.course_id from course_module m join course_version v on v.id=m.course_version_id where m.id=?", moduleId);
  }
  public Map<String,Object> getLessonResourceContext(UUID resourceLinkId) {
    return jdbc.queryForMap("select r.id resource_link_id,l.id lesson_id,m.course_version_id,v.course_id,r.library_resource_id,r.resource_label,r.required_for_completion from course_lesson_resource r join course_lesson l on l.id=r.lesson_id join course_module m on m.id=l.module_id join course_version v on v.id=m.course_version_id where r.id=?", resourceLinkId);
  }
  public Map<String,Object> authoringCourse(UUID courseId) {
    return jdbc.queryForMap("select * from course where id=?", courseId);
  }
  public List<Map<String,Object>> authoringVersions(UUID courseId) { return jdbc.queryForList("select * from course_version where course_id=? order by version_no desc",courseId); }
  public List<Map<String,Object>> authoringCourses(UUID userId, boolean admin) {
    if (admin) return jdbc.queryForList("select c.id,c.slug,c.status,c.organization_id,c.created_by_user_id,c.updated_at from course c order by c.updated_at desc");
    return jdbc.queryForList("select distinct c.id,c.slug,c.status,c.organization_id,c.created_by_user_id,c.updated_at from course c left join organization_membership m on m.organization_id=c.organization_id and m.user_id=? and m.status='ACTIVE' left join organization_authority_grant g on g.membership_id=m.id and g.authority='MANAGE_CONTENT' and g.active left join organization_course_permission cp on cp.membership_id=m.id and cp.course_id=c.id and cp.permission='EDIT' and cp.active where c.created_by_user_id=? or g.id is not null or cp.id is not null order by c.updated_at desc", userId, userId);
  }
  public List<Map<String,Object>> authoringModules(UUID courseId) { return jdbc.queryForList("select m.* from course_module m join course_version v on v.id=m.course_version_id where v.course_id=? order by v.version_no desc,m.position",courseId); }
  public List<Map<String,Object>> authoringLessons(UUID courseId) { return jdbc.queryForList("select l.*,m.course_version_id,m.position module_position from course_lesson l join course_module m on m.id=l.module_id join course_version v on v.id=m.course_version_id where v.course_id=? order by v.version_no desc,m.position,l.position",courseId); }
  public List<Map<String,Object>> authoringResources(UUID courseId) { return jdbc.queryForList("select r.*,l.module_id,m.course_version_id,lr.resource_type,lr.title resource_title from course_lesson_resource r join course_lesson l on l.id=r.lesson_id join course_module m on m.id=l.module_id join course_version v on v.id=m.course_version_id left join library_resource lr on lr.id=r.library_resource_id where v.course_id=? order by v.version_no desc,m.position,l.position,r.position",courseId); }
  public List<Map<String,Object>> authoringLessonQuizzes(UUID courseId) { return jdbc.queryForList("select q.*,l.module_id,m.course_version_id from lesson_quiz q join course_lesson l on l.id=q.lesson_id join course_module m on m.id=l.module_id join course_version v on v.id=m.course_version_id where v.course_id=? order by v.version_no desc,m.position,l.position",courseId); }
  public List<Map<String,Object>> authoringLessonQuizQuestions(UUID courseId) { return jdbc.queryForList("select q.id lesson_quiz_id,qq.question_version_id,qq.position,qq.points,qv.stem,qv.difficulty,qv.explanation from lesson_quiz q join course_lesson l on l.id=q.lesson_id join course_module m on m.id=l.module_id join course_version v on v.id=m.course_version_id join lesson_quiz_question qq on qq.lesson_quiz_id=q.id join question_version qv on qv.id=qq.question_version_id where v.course_id=? order by v.version_no desc,m.position,l.position,qq.position",courseId); }
  public List<Map<String,Object>> authoringQuestionOptions(UUID courseId) { return jdbc.queryForList("select q.id lesson_quiz_id,qq.question_version_id,o.id option_id,o.position,o.body,o.is_correct from lesson_quiz q join course_lesson l on l.id=q.lesson_id join course_module m on m.id=l.module_id join course_version v on v.id=m.course_version_id join lesson_quiz_question qq on qq.lesson_quiz_id=q.id join question_option o on o.question_version_id=qq.question_version_id where v.course_id=? order by v.version_no desc,m.position,l.position,qq.position,o.position",courseId); }
  public List<Map<String,Object>> authoringAssignments(UUID courseId) { return jdbc.queryForList("select a.*,l.module_id from assignment a left join course_lesson l on l.id=a.lesson_id join course_version v on v.id=a.course_version_id where v.course_id=? order by v.version_no desc,l.position,a.title",courseId); }
  public List<Map<String,Object>> authoringAssignmentRubric(UUID courseId) { return jdbc.queryForList("select a.id assignment_id,rc.id criterion_id,rc.position,rc.criterion,rc.max_points from assignment a join course_version v on v.id=a.course_version_id join assignment_rubric_criterion rc on rc.assignment_id=a.id where v.course_id=? order by v.version_no desc,a.title,rc.position",courseId); }
  public void updateVersion(UUID versionId,String title,String summary,String description,UUID coverId,Integer learningDays,Integer certificationDays,int completionPercent,boolean certificateEnabled,long priceMinor,String currency) {
    jdbc.update("update course_version set title=?,summary=?,description=?,cover_media_asset_id=?,learning_duration_days=?,certification_deadline_days=?,completion_min_lesson_percent=?,certificate_enabled=?,price_minor=?,currency=? where id=? and status='DRAFT'", title,summary,description,coverId,learningDays,certificationDays,completionPercent,certificateEnabled,priceMinor,currency,versionId);
  }
  public void updateModule(UUID id,String title,String description) { jdbc.update("update course_module set title=?,description=? where id=?",title,description,id); }
  public void deleteModule(UUID id) { jdbc.update("delete from course_module where id=?",id); }
  public void updateLesson(UUID id,String title,String body,boolean required) { jdbc.update("update course_lesson set title=?,body=?,required_for_completion=? where id=?",title,body,required,id); }
  public void deleteLesson(UUID id) { jdbc.update("delete from course_lesson where id=?",id); }
  public void updateLessonResource(UUID id,UUID libraryResourceId,String label,boolean required) { jdbc.update("update course_lesson_resource set library_resource_id=?,resource_label=?,required_for_completion=? where id=?",libraryResourceId,label,required,id); }
  public void deleteLessonResource(UUID id) { jdbc.update("delete from course_lesson_resource where id=?",id); }
  public boolean lessonHasOtherContent(UUID lessonId, UUID exceptResourceLinkId) {
    return Boolean.TRUE.equals(jdbc.queryForObject("select exists(select 1 from course_lesson_resource where lesson_id=? and id<>?) or exists(select 1 from lesson_quiz where lesson_id=?) or exists(select 1 from assignment where lesson_id=?)", Boolean.class, lessonId, exceptResourceLinkId, lessonId, lessonId));
  }
  public List<UUID> moduleIds(UUID versionId) { return jdbc.query("select id from course_module where course_version_id=? order by position", (rs,row)->rs.getObject(1,UUID.class), versionId); }
  public List<UUID> lessonIds(UUID moduleId) { return jdbc.query("select id from course_lesson where module_id=? order by position", (rs,row)->rs.getObject(1,UUID.class), moduleId); }
  public List<UUID> resourceLinkIds(UUID lessonId) { return jdbc.query("select id from course_lesson_resource where lesson_id=? order by position", (rs,row)->rs.getObject(1,UUID.class), lessonId); }
  public void reorderModules(UUID versionId, List<UUID> orderedIds) {
    shiftPositions("course_module", "course_version_id", versionId, orderedIds.size());
    for (int i=0;i<orderedIds.size();i++) jdbc.update("update course_module set position=? where id=? and course_version_id=?", i+1, orderedIds.get(i), versionId);
  }
  public void reorderLessons(UUID moduleId, List<UUID> orderedIds) {
    shiftPositions("course_lesson", "module_id", moduleId, orderedIds.size());
    for (int i=0;i<orderedIds.size();i++) jdbc.update("update course_lesson set position=? where id=? and module_id=?", i+1, orderedIds.get(i), moduleId);
  }
  public void reorderLessonResources(UUID lessonId, List<UUID> orderedIds) {
    shiftPositions("course_lesson_resource", "lesson_id", lessonId, orderedIds.size());
    for (int i=0;i<orderedIds.size();i++) jdbc.update("update course_lesson_resource set position=? where id=? and lesson_id=?", i+1, orderedIds.get(i), lessonId);
  }
  private void shiftPositions(String table, String ownerColumn, UUID ownerId, int count) {
    // Table/column names are fixed internal constants at each call site, never request input.
    Integer maximum=jdbc.queryForObject("select coalesce(max(position),0) from "+table+" where "+ownerColumn+"=?",Integer.class,ownerId);
    long offset=(long)(maximum==null?0:maximum)+Math.max(count,1)+1L;
    if((long)(maximum==null?0:maximum)+offset>Integer.MAX_VALUE)
      throw com.skillproof.backend.common.domain.BusinessException.conflict("POSITION_RANGE_EXHAUSTED","Cannot reorder children because the available position range is exhausted");
    jdbc.update("update "+table+" set position=position+? where "+ownerColumn+"=?", (int)offset, ownerId);
  }
  public void deleteDraftVersion(UUID id) { jdbc.update("delete from course_version where id=? and status='DRAFT'",id); }
  public boolean existsLesson(UUID lessonId,UUID enrollmentId) { return Boolean.TRUE.equals(jdbc.queryForObject("select exists(select 1 from course_lesson l join course_module m on m.id=l.module_id join enrollment e on e.course_version_id=m.course_version_id where l.id=? and e.id=?)",Boolean.class,lessonId,enrollmentId)); }
  public List<Map<String,Object>> lessonProgressHistory(UUID enrollmentId) { return jdbc.queryForList("select l.id lesson_id,m.position module_position,l.position lesson_position,l.title,l.required_for_completion,coalesce(p.status,'NOT_STARTED') status,p.started_at,p.completed_at from enrollment e join course_module m on m.course_version_id=e.course_version_id join course_lesson l on l.module_id=m.id left join lesson_progress p on p.enrollment_id=e.id and p.lesson_id=l.id where e.id=? order by m.position,l.position",enrollmentId); }
  public List<Map<String,Object>> completionHistory(UUID enrollmentId) { return jdbc.queryForList("select id,status,evidence_snapshot,evaluated_at from completion_evaluation where enrollment_id=? order by evaluated_at desc",enrollmentId); }
  public UUID createModule(UUID versionId, int position, String title, String description) {
    return jdbc.queryForObject("insert into course_module(course_version_id,position,title,description) values(?,?,?,?) returning id", UUID.class, versionId, position, title, description);
  }
  public UUID createLesson(UUID moduleId, int position, String title, String body, boolean required, UUID resourceId, String resourceLabel) {
    return jdbc.queryForObject("with l as (insert into course_lesson(module_id,position,title,body,required_for_completion) values(?,?,?,?,?) returning id), r as (insert into course_lesson_resource(lesson_id,library_resource_id,position,resource_label) select id,?,1,? from l where ?::uuid is not null or ?::varchar is not null returning lesson_id) select id from l", UUID.class, moduleId, position, title, body, required, resourceId, resourceLabel, resourceId, resourceLabel);
  }
  public void addLessonResource(UUID lessonId, UUID resourceId, String label, int position, boolean required) {
    jdbc.update("insert into course_lesson_resource(lesson_id,library_resource_id,position,resource_label,required_for_completion) values(?,?,?,?,?)", lessonId, resourceId, position, label, required);
  }
  public void submitReview(UUID versionId) {
    int changed=jdbc.update("update course_version set status='PENDING_REVIEW' where id=? and status='DRAFT'", versionId);
    if(changed!=1)throw new IllegalStateException("Course version is not editable for review");
  }
  public void review(UUID versionId, UUID reviewerId, boolean approved, String reason) {
    String status = approved ? "PUBLISHED" : "REJECTED";
    int changed=jdbc.update("update course_version set status=?,published_at=case when ? then now() else published_at end where id=? and status='PENDING_REVIEW'", status, approved, versionId);
    if(changed!=1)throw new IllegalStateException("Course version is not pending review");
    jdbc.update("insert into course_version_review(course_version_id,reviewer_user_id,decision,reason) values(?,?,?,?)", versionId, reviewerId, approved ? "APPROVED" : "REJECTED", reason);
    if (approved) {
      jdbc.update("update course set status='PUBLISHED' where id=(select course_id from course_version where id=?)", versionId);
      jdbc.update("insert into library_resource(created_by_user_id,resource_type,title,description,body,course_version_id,visibility,status,reviewed_by_user_id,reviewed_at) select c.created_by_user_id,'COURSE',v.title,v.summary,v.description,v.id,'PUBLIC','PUBLISHED',?,now() from course_version v join course c on c.id=v.course_id where v.id=? on conflict(course_version_id) do update set title=excluded.title,description=excluded.description,body=excluded.body,visibility='PUBLIC',status='PUBLISHED',reviewed_by_user_id=excluded.reviewed_by_user_id,reviewed_at=now()", reviewerId, versionId);
    }
  }
  public Map<String,Object> enrollmentOffer(UUID version){return jdbc.queryForMap("select c.id course_id,c.status course_status,v.status version_status,v.price_minor version_price,v.currency,coalesce(p.active,true) sale_active,coalesce(p.access_mode,'PUBLIC') access_mode,coalesce(p.learning_price_minor,v.price_minor) learning_price_minor,p.enrollment_open_at,p.enrollment_close_at from course_version v join course c on c.id=v.course_id left join course_sale_policy p on p.course_version_id=v.id where v.id=?",version);}
  public boolean hasApprovedAccessRequest(UUID learner,UUID version){return Boolean.TRUE.equals(jdbc.queryForObject("select exists(select 1 from access_request where learner_id=? and course_version_id=? and status='APPROVED')",Boolean.class,learner,version));}
  public boolean hasAcceptedInvitation(UUID learner,UUID version){return Boolean.TRUE.equals(jdbc.queryForObject("select exists(select 1 from learner_access_invitation where accepted_by_user_id=? and course_version_id=? and status='ACCEPTED')",Boolean.class,learner,version));}
  public UUID enroll(UUID learnerId, UUID courseId, UUID versionId) {
    return jdbc.queryForObject("insert into enrollment(learner_id,course_id,course_version_id) values(?,?,?) returning id", UUID.class, learnerId, courseId, versionId);
  }
  public List<Map<String,Object>> enrollments(UUID userId) {
    return jdbc.queryForList("select e.*,c.slug,v.title,coalesce(sp.certificate_price_minor,0) certificate_price_minor,cp.id certification_program_id,ce.status certificate_eligibility_status,ce.reason certificate_eligibility_reason,exists(select 1 from payment_order po where po.learner_id=e.learner_id and po.course_version_id=e.course_version_id and po.order_type='CERTIFICATE_FEE' and po.status='PAID') certificate_fee_paid from enrollment e join course c on c.id=e.course_id join course_version v on v.id=e.course_version_id left join course_sale_policy sp on sp.course_version_id=e.course_version_id left join certification_program cp on cp.course_version_id=e.course_version_id and cp.status='APPROVED' left join certificate_eligibility ce on ce.certification_program_id=cp.id and ce.enrollment_id=e.id where e.learner_id=? order by e.enrolled_at desc", userId);
  }
  public Map<String,Object> enrollment(UUID enrollmentId) {
    return jdbc.queryForMap("select * from enrollment where id=?", enrollmentId);
  }
  public List<Map<String,Object>> courseEnrollments(UUID courseId, int limit, int offset) {
    return jdbc.queryForList("""
        select e.id enrollment_id,e.learner_id,u.display_name learner_name,u.email learner_email,e.status,
               e.enrolled_at,e.learning_deadline_at,e.certification_deadline_at,e.completed_at,
               coalesce((select count(*) from course_lesson l join course_module m on m.id=l.module_id
                         where m.course_version_id=e.course_version_id and l.required_for_completion),0) required_lessons,
               coalesce((select count(*) from lesson_progress lp join course_lesson l on l.id=lp.lesson_id
                         join course_module m on m.id=l.module_id where lp.enrollment_id=e.id and lp.status='COMPLETED'
                         and l.required_for_completion and m.course_version_id=e.course_version_id),0) completed_lessons,
               coalesce((select count(*) from assignment_submission s where s.enrollment_id=e.id),0) assignment_submissions
        from enrollment e join user_account u on u.id=e.learner_id where e.course_id=?
        order by e.enrolled_at desc,e.id limit ? offset ?
        """, courseId, limit, offset);
  }
  public boolean lessonRequirementsPassed(UUID enrollment,UUID lesson){return Boolean.TRUE.equals(jdbc.queryForObject("select exists(select 1 from course_lesson l join course_module m on m.id=l.module_id join enrollment e on e.course_version_id=m.course_version_id where e.id=? and l.id=? and not exists(select 1 from lesson_quiz q where q.lesson_id=l.id and q.required_for_completion and not exists(select 1 from lesson_quiz_attempt a where a.lesson_quiz_id=q.id and a.enrollment_id=e.id and a.status='PASSED')) and not exists(select 1 from assignment a where a.lesson_id=l.id and a.required_for_completion and not exists(select 1 from assignment_submission s where s.assignment_id=a.id and s.enrollment_id=e.id and s.context='LESSON' and s.passed=true)))",Boolean.class,enrollment,lesson));}
  public void setLessonProgress(UUID enrollmentId, UUID lessonId, String status) {
    jdbc.update("insert into lesson_progress(enrollment_id,lesson_id,status,started_at,completed_at) values(?,?,?,case when ?='NOT_STARTED' then null else now() end,case when ?='COMPLETED' then now() else null end) on conflict(enrollment_id,lesson_id) do update set status=case when lesson_progress.status='COMPLETED' then 'COMPLETED' else excluded.status end,started_at=coalesce(lesson_progress.started_at,excluded.started_at),completed_at=excluded.completed_at", enrollmentId, lessonId, status, status, status);
  }
  public Map<String,Object> progress(UUID enrollmentId) {
    return jdbc.queryForMap("select e.id enrollment_id,e.status enrollment_status,e.learning_deadline_at,e.certification_deadline_at,count(l.id) filter(where l.required_for_completion) required_lessons,count(lp.lesson_id) filter(where lp.status='COMPLETED' and l.required_for_completion) completed_lessons,case when count(l.id) filter(where l.required_for_completion)=0 then 100 else round(100.0*count(lp.lesson_id) filter(where lp.status='COMPLETED' and l.required_for_completion)/count(l.id) filter(where l.required_for_completion),2) end progress_percent from enrollment e join course_module m on m.course_version_id=e.course_version_id join course_lesson l on l.module_id=m.id left join lesson_progress lp on lp.enrollment_id=e.id and lp.lesson_id=l.id where e.id=? group by e.id", enrollmentId);
  }
  public Map<String,Object> completionRequirements(UUID enrollmentId) {
    return jdbc.queryForMap("""
        select e.id enrollment_id,e.course_version_id,
          coalesce((select count(*) from course_lesson l join course_module m on m.id=l.module_id
            where m.course_version_id=e.course_version_id and l.required_for_completion),0) required_lessons,
          coalesce((select count(*) from course_lesson l join course_module m on m.id=l.module_id
            where m.course_version_id=e.course_version_id and l.required_for_completion
              and exists(select 1 from lesson_progress p where p.enrollment_id=e.id and p.lesson_id=l.id and p.status='COMPLETED')),0) completed_required_lessons,
          coalesce((select count(*) from lesson_quiz q join course_lesson l on l.id=q.lesson_id
            join course_module m on m.id=l.module_id where m.course_version_id=e.course_version_id
              and l.required_for_completion and q.required_for_completion),0) required_quizzes,
          coalesce((select count(*) from lesson_quiz q join course_lesson l on l.id=q.lesson_id
            join course_module m on m.id=l.module_id where m.course_version_id=e.course_version_id
              and l.required_for_completion and q.required_for_completion
              and exists(select 1 from lesson_quiz_attempt a where a.lesson_quiz_id=q.id and a.enrollment_id=e.id and a.status='PASSED')),0) passed_required_quizzes,
          coalesce((select count(*) from assignment a join course_module m on m.course_version_id=a.course_version_id
            join course_lesson l on l.id=a.lesson_id and l.module_id=m.id where a.course_version_id=e.course_version_id
              and l.required_for_completion and a.required_for_completion),0) required_assignments,
          coalesce((select count(*) from assignment a join course_lesson l on l.id=a.lesson_id
            join course_module m on m.id=l.module_id where a.course_version_id=e.course_version_id
              and l.required_for_completion and a.required_for_completion
              and exists(select 1 from assignment_submission s where s.assignment_id=a.id and s.enrollment_id=e.id and s.context='LESSON' and s.passed=true)),0) passed_required_assignments,
          coalesce((select count(*) from assessment a where a.course_version_id=e.course_version_id and a.status='PUBLISHED'),0) final_assessments,
          coalesce((select count(*) from assessment a where a.course_version_id=e.course_version_id and a.status='PUBLISHED'
              and exists(select 1 from assessment_attempt x where x.assessment_id=a.id and x.enrollment_id=e.id and x.status='PASSED')),0) passed_final_assessments
        from enrollment e where e.id=?
        """,enrollmentId);
  }
  public UUID evaluateCompletion(UUID enrollmentId, String status, String snapshotJson) {
    return jdbc.queryForObject("insert into completion_evaluation(enrollment_id,status,evidence_snapshot) values(?,? ,?::jsonb) on conflict(enrollment_id) do update set status=excluded.status,evidence_snapshot=excluded.evidence_snapshot,evaluated_at=now() returning id", UUID.class, enrollmentId, status, snapshotJson);
  }
  public int markEnrollmentCompleted(UUID enrollmentId){return jdbc.update("update enrollment set status='COMPLETED',completed_at=coalesce(completed_at,now()) where id=? and status='ACTIVE'",enrollmentId);
  }
}

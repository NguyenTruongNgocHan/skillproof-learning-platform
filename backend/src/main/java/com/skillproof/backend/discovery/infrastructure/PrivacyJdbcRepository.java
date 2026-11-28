package com.skillproof.backend.discovery.infrastructure;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class PrivacyJdbcRepository {
  private final JdbcTemplate db;
  public PrivacyJdbcRepository(JdbcTemplate db) { this.db = db; }

  public List<Map<String,Object>> consents(UUID user) {
    return db.queryForList("select purpose,consent_version,granted,recorded_at,withdrawn_at from research_consent where user_id=? order by recorded_at desc", user);
  }
  public UUID recordConsent(UUID user,String purpose,String version,boolean granted) {
    db.update("update research_consent set withdrawn_at=coalesce(withdrawn_at,now()) where user_id=? and purpose=? and withdrawn_at is null",user,purpose);
    return db.queryForObject("insert into research_consent(user_id,purpose,consent_version,granted,withdrawn_at) values(?,?,?,?,case when ? then null else now() end) returning id",UUID.class,user,purpose,version,granted,granted);
  }
  public UUID createDataRequest(UUID user,String type,String purpose,String reason) {
    return db.queryForObject("insert into research_data_request(requester_user_id,request_type,requested_purpose,reason) values(?,?,?,?) returning id",UUID.class,user,type,purpose,reason);
  }
  public List<Map<String,Object>> ownRequests(UUID user) { return db.queryForList("select id,request_type,status,reason,submitted_at,decided_at from research_data_request where requester_user_id=? order by submitted_at desc",user); }
  public String approvedRequestType(UUID id,UUID user){return db.queryForObject("select request_type from research_data_request where id=? and requester_user_id=? and status='APPROVED'",String.class,id,user);}
  public Map<String,Object> exportAccount(UUID user){return db.queryForMap("select id,email,display_name,role,created_at,headline,bio,locale,timezone from user_account where id=?",user);}
  public Map<String,Object> exportLearning(UUID user){Map<String,Object> data=new java.util.LinkedHashMap<>();data.put("enrollments",db.queryForList("select e.id,e.course_id,e.course_version_id,e.status,e.enrolled_at,e.learning_deadline_at,e.certification_deadline_at,e.completed_at from enrollment e where e.learner_id=? order by e.enrolled_at",user));data.put("lessonProgress",db.queryForList("select enrollment_id,lesson_id,status,started_at,completed_at from lesson_progress where enrollment_id in(select id from enrollment where learner_id=?)",user));data.put("assignmentSubmissions",db.queryForList("select s.id,s.assignment_id,s.enrollment_id,s.attempt_no,s.context,s.status,s.answer_text,s.submitted_at,s.score_percent,s.passed,s.feedback,s.graded_at from assignment_submission s join enrollment e on e.id=s.enrollment_id where e.learner_id=? order by s.created_at",user));data.put("assessmentAttempts",db.queryForList("select a.id,a.assessment_id,a.enrollment_id,a.attempt_no,a.status,a.score_percent,a.started_at,a.submitted_at,a.completed_at from assessment_attempt a join enrollment e on e.id=a.enrollment_id where e.learner_id=? order by a.started_at",user));data.put("certificates",db.queryForList("select id,credential_id,status,issued_at,revoked_at,credential_hash,metadata_uri from certificate where learner_id=? order by issued_at",user));data.put("activitySessions",db.queryForList("select id,enrollment_id,target_type,target_id,status,started_at,ended_at,credited_seconds from learning_activity_session where learner_id=? order by started_at",user));return data;}
  public List<Map<String,Object>> exportPreferences(UUID user){return db.queryForList("select * from learner_preferences where user_id=?",user);}
  public List<Map<String,Object>> exportInterests(UUID user){return db.queryForList("select label,source,created_at from learner_interest where user_id=? order by label",user);}
  public List<Map<String,Object>> exportTalent(UUID user){return db.queryForList("select s.id,s.name,ts.proficiency from talent_profile p join talent_skill ts on ts.profile_id=p.id join skill s on s.id=ts.skill_id where p.user_id=? order by s.name",user);}
  public int completeRequest(UUID id,UUID user){return db.update("update research_data_request set status='COMPLETED' where id=? and requester_user_id=? and status='APPROVED'",id,user);}
  public void anonymizeLearner(UUID id){db.update("update auth_session set revoked_at=coalesce(revoked_at,now()) where user_account_id=?",id);db.update("update auth_token set revoked_at=coalesce(revoked_at,now()) where user_account_id=?",id);db.update("delete from oauth_account where user_account_id=?",id);db.update("delete from learner_wallet_binding where user_id=?",id);db.update("delete from notification where recipient_user_id=?",id);db.update("delete from discovery_interaction where user_id=?",id);db.update("delete from talent_profile where user_id=?",id);db.update("delete from learner_preferences where user_id=?",id);db.update("delete from learner_interest where user_id=?",id);db.update("update user_account set email='deleted+'||id::text||'@privacy.invalid',display_name='Deleted account',password_hash=null,headline=null,bio=null,locale='vi-VN',timezone='UTC',avatar_media_asset_id=null,status='DISABLED',updated_at=now() where id=?",id);}
  public List<Map<String,Object>> pendingRequests() { return db.queryForList("select id,requester_user_id,request_type,requested_purpose,reason,submitted_at from research_data_request where status='PENDING' order by submitted_at"); }
  public int decideRequest(UUID id,UUID admin,boolean approve) {
    return db.update("update research_data_request set status=?,reviewer_user_id=?,decided_at=now() where id=? and status='PENDING' and requester_user_id<>?",approve?"APPROVED":"REJECTED",admin,id,admin);
  }
  public boolean cancelRequest(UUID id,UUID user) { return db.update("update research_data_request set status='CANCELLED' where id=? and requester_user_id=? and status='PENDING'",id,user)==1; }
  public boolean hasApprovedResearchAccess(UUID user,String purpose) {
    return Boolean.TRUE.equals(db.queryForObject("select exists(select 1 from research_data_request where requester_user_id=? and request_type='RESEARCH_ACCESS' and requested_purpose=? and status='APPROVED')",Boolean.class,user,purpose));
  }
  public boolean ownsRequest(UUID id,UUID user) { return Boolean.TRUE.equals(db.queryForObject("select exists(select 1 from research_data_request where id=? and requester_user_id=?)",Boolean.class,id,user)); }
  public boolean mayContact(UUID learner) { return Boolean.TRUE.equals(db.queryForObject("select exists(select 1 from talent_privacy_setting where user_id=? and allow_organization_contact)",Boolean.class,learner)); }
  public boolean learner(UUID user) { return Boolean.TRUE.equals(db.queryForObject("select exists(select 1 from user_account where id=? and role in ('LEARNER','ORGANIZER') and status='ACTIVE')",Boolean.class,user)); }
  public UUID createConnection(UUID org,UUID learner,UUID requester,String message) {
    return db.queryForObject("insert into organization_learner_connection(organization_id,learner_user_id,requested_by_user_id,message) values(?,?,?,?) "
        + "on conflict(organization_id,learner_user_id) do update set requested_by_user_id=excluded.requested_by_user_id,message=excluded.message,status='PENDING',created_at=now(),decided_at=null "
        + "where organization_learner_connection.status in('DECLINED','REVOKED') returning id",UUID.class,org,learner,requester,message);
  }
  public List<Map<String,Object>> connections(UUID learner) { return db.queryForList("select c.id,c.organization_id,r.display_name organization_name,c.status,c.message,c.created_at,c.decided_at from organization_learner_connection c join organization o on o.id=c.organization_id join organization_revision r on r.id=o.current_revision_id where c.learner_user_id=? order by c.created_at desc",learner); }
  public List<Map<String,Object>> organizationConnections(UUID organization) { return db.queryForList("select c.id,c.learner_user_id,u.display_name learner_name,c.status,c.message,c.created_at,c.decided_at from organization_learner_connection c join user_account u on u.id=c.learner_user_id where c.organization_id=? order by c.created_at desc",organization); }
  public Map<String,Object> connection(UUID id) { return db.queryForMap("select * from organization_learner_connection where id=? for update",id); }
  public int decideConnection(UUID id,UUID learner,String decision) {
    return db.update("update organization_learner_connection set status=?,decided_at=now() where id=? and learner_user_id=? and ((? in('ACCEPTED','DECLINED') and status='PENDING') or (?='REVOKED' and status='ACCEPTED') or (?='BLOCKED' and status in('PENDING','ACCEPTED'))) ",decision,id,learner,decision,decision,decision);
  }
  public List<Map<String,Object>> researchAggregate(String purpose) {
    return db.queryForList("select consent_version,count(distinct user_id) consenting_learners from research_consent c where purpose=? and granted and withdrawn_at is null "
        + "and not exists(select 1 from research_consent later where later.user_id=c.user_id and later.purpose=c.purpose and later.recorded_at>c.recorded_at) "
        + "group by consent_version having count(distinct user_id)>=10 order by consent_version",purpose);
  }
}

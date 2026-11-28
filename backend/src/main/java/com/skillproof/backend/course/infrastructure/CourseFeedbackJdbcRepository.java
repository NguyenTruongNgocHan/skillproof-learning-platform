package com.skillproof.backend.course.infrastructure;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class CourseFeedbackJdbcRepository {
  private final JdbcTemplate db;
  public CourseFeedbackJdbcRepository(JdbcTemplate db) { this.db = db; }

  public boolean publicCourse(UUID courseId) {
    return Boolean.TRUE.equals(db.queryForObject("select exists(select 1 from course c join course_version v on v.course_id=c.id where c.id=? and c.status='PUBLISHED' and v.status='PUBLISHED')", Boolean.class, courseId));
  }
  public boolean eligibleEnrollment(UUID courseId, UUID learnerId) {
    return Boolean.TRUE.equals(db.queryForObject("select exists(select 1 from enrollment where course_id=? and learner_id=? and status in('ACTIVE','COMPLETED','EXPIRED'))", Boolean.class, courseId, learnerId));
  }
  public UUID enrollmentForReview(UUID courseId, UUID learnerId) {
    return db.queryForObject("select id from enrollment where course_id=? and learner_id=? and status in('ACTIVE','COMPLETED','EXPIRED') order by enrolled_at desc limit 1", UUID.class, courseId, learnerId);
  }
  public Map<String,Object> feedbackSummary(UUID courseId) {
    return db.queryForMap("select count(*) filter(where deleted_at is null and moderation_status='VISIBLE') review_count,round(avg(rating) filter(where deleted_at is null and moderation_status='VISIBLE'),2) average_rating,(select count(*) from course_comment c where c.course_id=? and c.deleted_at is null and c.moderation_status='VISIBLE' and c.parent_comment_id is null) comment_count from course_review where course_id=?", courseId, courseId);
  }
  public List<Map<String,Object>> reviews(UUID courseId,int limit,int offset) {
    return db.queryForList("select r.id,r.learner_id,u.display_name learner_name,r.rating,r.body,r.created_at,r.updated_at from course_review r join user_account u on u.id=r.learner_id where r.course_id=? and r.deleted_at is null and r.moderation_status='VISIBLE' order by r.created_at desc,r.id limit ? offset ?",courseId,limit,offset);
  }
  public Map<String,Object> ownReview(UUID courseId,UUID learnerId) {
    List<Map<String,Object>> rows=db.queryForList("select id,course_id,learner_id,enrollment_id,rating,body,created_at,updated_at from course_review where course_id=? and learner_id=? and deleted_at is null",courseId,learnerId);
    return rows.isEmpty()?null:rows.getFirst();
  }
  public UUID createReview(UUID courseId,UUID learnerId,int rating,String body) {
    return db.queryForObject("insert into course_review(course_id,learner_id,enrollment_id,rating,body) values(?,?,(select id from enrollment where course_id=? and learner_id=? and status in('ACTIVE','COMPLETED','EXPIRED') order by enrolled_at desc limit 1),?,?) returning id",UUID.class,courseId,learnerId,courseId,learnerId,rating,body);
  }
  public int updateReview(UUID id,UUID learnerId,int rating,String body) {
    return db.update("update course_review set rating=?,body=? where id=? and learner_id=? and deleted_at is null and moderation_status='VISIBLE'",rating,body,id,learnerId);
  }
  public int deleteReview(UUID id,UUID learnerId) { return db.update("update course_review set deleted_at=now(),body=null where id=? and learner_id=? and deleted_at is null",id,learnerId); }
  public List<Map<String,Object>> comments(UUID courseId,int limit,int offset) {
    return db.queryForList("select c.id,c.course_id,c.author_user_id,u.display_name author_name,c.parent_comment_id,c.body,c.created_at,c.updated_at from course_comment c join user_account u on u.id=c.author_user_id where c.course_id=? and c.deleted_at is null and c.moderation_status='VISIBLE' order by c.created_at,c.id limit ? offset ?",courseId,limit,offset);
  }
  public boolean visibleComment(UUID courseId,UUID commentId) {
    return Boolean.TRUE.equals(db.queryForObject("select exists(select 1 from course_comment where id=? and course_id=? and deleted_at is null and moderation_status='VISIBLE')",Boolean.class,commentId,courseId));
  }
  public UUID createComment(UUID courseId,UUID author,UUID parent,String body) {
    return db.queryForObject("insert into course_comment(course_id,author_user_id,parent_comment_id,body) values(?,?,?,?) returning id",UUID.class,courseId,author,parent,body);
  }
  public int updateComment(UUID id,UUID author,String body) { return db.update("update course_comment set body=? where id=? and author_user_id=? and deleted_at is null and moderation_status='VISIBLE'",body,id,author); }
  public int deleteComment(UUID id,UUID author) { return db.update("update course_comment set deleted_at=now(),body='[deleted]' where id=? and author_user_id=? and deleted_at is null",id,author); }
  public UUID createCourseReport(UUID courseId,UUID reporter,String reason,String details) {
    return db.queryForObject("insert into course_feedback_report(course_id,reporter_user_id,target_type,reason_code,details) values(?,?,'COURSE',?,?) returning id",UUID.class,courseId,reporter,reason,details);
  }
  public UUID createReviewReport(UUID courseId,UUID reviewId,UUID reporter,String reason,String details) {
    return db.queryForObject("insert into course_feedback_report(course_id,reporter_user_id,target_type,review_id,reason_code,details) select course_id,?,'REVIEW',id,?,? from course_review where id=? and course_id=? and deleted_at is null returning id",UUID.class,reporter,reason,details,reviewId,courseId);
  }
  public UUID createCommentReport(UUID courseId,UUID commentId,UUID reporter,String reason,String details) {
    return db.queryForObject("insert into course_feedback_report(course_id,reporter_user_id,target_type,comment_id,reason_code,details) select course_id,?,'COMMENT',id,?,? from course_comment where id=? and course_id=? and deleted_at is null returning id",UUID.class,reporter,reason,details,commentId,courseId);
  }
  public List<Map<String,Object>> reportQueue(String status,int limit,int offset) {
    return db.queryForList("select r.*,u.display_name reporter_name,coalesce(cr.body,cc.body,c.slug) target_summary from course_feedback_report r join user_account u on u.id=r.reporter_user_id join course c on c.id=r.course_id left join course_review cr on cr.id=r.review_id left join course_comment cc on cc.id=r.comment_id where (? is null or r.status=?) order by r.created_at,r.id limit ? offset ?",status,status,limit,offset);
  }
  public Map<String,Object> report(UUID id) { return db.queryForMap("select * from course_feedback_report where id=? for update",id); }
  public int decideReport(UUID id,UUID admin,String status,String reason,boolean hideTarget) {
    int changed=db.update("update course_feedback_report set status=?,reviewed_by_user_id=?,decision_reason=?,decided_at=now() where id=? and status='OPEN'",status,admin,reason,id);
    if(changed!=1)return 0;
    if(hideTarget&&"RESOLVED".equals(status)) {
      Map<String,Object> r=report(id);
      switch(String.valueOf(r.get("target_type"))) {
        case "COURSE" -> db.update("update course set status='ARCHIVED',updated_at=now() where id=?",r.get("course_id"));
        case "REVIEW" -> db.update("update course_review set moderation_status='HIDDEN',moderated_by_user_id=?,moderation_reason=? where id=?",admin,reason,r.get("review_id"));
        case "COMMENT" -> db.update("update course_comment set moderation_status='HIDDEN',moderated_by_user_id=?,moderation_reason=? where id=?",admin,reason,r.get("comment_id"));
        default -> throw new IllegalStateException("Unsupported course feedback report target");
      }
    }
    return 1;
  }
}

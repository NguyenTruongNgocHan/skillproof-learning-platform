package com.skillproof.backend.course.application;

import com.skillproof.backend.common.application.RequestValues;
import com.skillproof.backend.common.domain.BusinessException;
import com.skillproof.backend.course.infrastructure.CourseFeedbackJdbcRepository;
import com.skillproof.backend.identity.application.LearningAccountPolicy;
import com.skillproof.backend.identity.domain.AuthenticatedActor;
import com.skillproof.backend.organization.application.PermissionService;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CourseFeedbackService {
  private final CourseFeedbackJdbcRepository repo;
  private final PermissionService permissions;

  public CourseFeedbackService(CourseFeedbackJdbcRepository repo,PermissionService permissions) {
    this.repo=repo;this.permissions=permissions;
  }

  @Transactional(readOnly=true)
  public Map<String,Object> publicFeedback(AuthenticatedActor actor,UUID courseId,int limit,int offset) {
    requirePublicCourse(courseId);
    Map<String,Object> result=new LinkedHashMap<>();
    result.put("summary",repo.feedbackSummary(courseId));
    result.put("reviews",repo.reviews(courseId,pageSize(limit),Math.max(0,offset)));
    result.put("comments",repo.comments(courseId,pageSize(limit),Math.max(0,offset)));
    boolean canParticipate=LearningAccountPolicy.canLearn(actor)&&repo.eligibleEnrollment(courseId,actor.userId());
    result.put("canParticipate",canParticipate);
    if(canParticipate)result.put("myReview",repo.ownReview(courseId,actor.userId()));
    else result.put("myReview",null);
    return result;
  }

  @Transactional
  public UUID createReview(AuthenticatedActor actor,UUID courseId,Map<String,Object> body) {
    LearningAccountPolicy.requireLearningCapability(actor);requirePublicCourse(courseId);requireEnrolled(courseId,actor.userId());
    int rating=(int)RequestValues.longValue(body,"rating",0,1,5);
    String text=RequestValues.optionalText(body,"body",4000);
    try{return repo.createReview(courseId,actor.userId(),rating,text);}
    catch(DataAccessException e){throw BusinessException.conflict("COURSE_REVIEW_EXISTS","You can have one review for this course; edit your existing review instead");}
  }

  @Transactional
  public void updateReview(AuthenticatedActor actor,UUID id,Map<String,Object> body) {
    LearningAccountPolicy.requireLearningCapability(actor);
    int rating=(int)RequestValues.longValue(body,"rating",0,1,5);
    String text=RequestValues.optionalText(body,"body",4000);
    if(repo.updateReview(id,actor.userId(),rating,text)!=1)throw BusinessException.notFound("COURSE_REVIEW_NOT_FOUND","Your active course review was not found");
  }

  @Transactional
  public void deleteReview(AuthenticatedActor actor,UUID id) {
    LearningAccountPolicy.requireLearningCapability(actor);
    if(repo.deleteReview(id,actor.userId())!=1)throw BusinessException.notFound("COURSE_REVIEW_NOT_FOUND","Your active course review was not found");
  }

  @Transactional
  public UUID createComment(AuthenticatedActor actor,UUID courseId,Map<String,Object> body) {
    LearningAccountPolicy.requireLearningCapability(actor);requirePublicCourse(courseId);requireEnrolled(courseId,actor.userId());
    UUID parent=RequestValues.uuid(body,"parentCommentId",false);
    if(parent!=null&&!repo.visibleComment(courseId,parent))throw BusinessException.badRequest("PARENT_COMMENT_NOT_AVAILABLE","Replies must target a visible comment in the same course");
    String text=RequestValues.requiredText(body,"body",4000);
    try{return repo.createComment(courseId,actor.userId(),parent,text);}
    catch(DataAccessException e){throw BusinessException.badRequest("INVALID_PARENT_COMMENT","Parent comment does not belong to this course");}
  }

  @Transactional
  public void updateComment(AuthenticatedActor actor,UUID id,Map<String,Object> body) {
    LearningAccountPolicy.requireLearningCapability(actor);
    String text=RequestValues.requiredText(body,"body",4000);
    if(repo.updateComment(id,actor.userId(),text)!=1)throw BusinessException.notFound("COURSE_COMMENT_NOT_FOUND","Your active course comment was not found");
  }

  @Transactional
  public void deleteComment(AuthenticatedActor actor,UUID id) {
    LearningAccountPolicy.requireLearningCapability(actor);
    if(repo.deleteComment(id,actor.userId())!=1)throw BusinessException.notFound("COURSE_COMMENT_NOT_FOUND","Your active course comment was not found");
  }

  @Transactional
  public UUID report(AuthenticatedActor actor,UUID courseId,Map<String,Object> body) {
    LearningAccountPolicy.requireLearningCapability(actor);requirePublicCourse(courseId);
    String type=RequestValues.requiredText(body,"targetType",16).toUpperCase(java.util.Locale.ROOT);
    String reason=RequestValues.requiredText(body,"reasonCode",40).toUpperCase(java.util.Locale.ROOT);
    String details=RequestValues.optionalText(body,"details",2000);
    try{return switch(type){
      case "COURSE" -> repo.createCourseReport(courseId,actor.userId(),reason,details);
      case "REVIEW" -> repo.createReviewReport(courseId,RequestValues.uuid(body,"reviewId",true),actor.userId(),reason,details);
      case "COMMENT" -> repo.createCommentReport(courseId,RequestValues.uuid(body,"commentId",true),actor.userId(),reason,details);
      default -> throw BusinessException.badRequest("INVALID_REPORT_TARGET","Report target must be COURSE, REVIEW or COMMENT");
    };}catch(EmptyResultDataAccessException e){throw BusinessException.notFound("REPORT_TARGET_NOT_FOUND","Reported content was not found in this course");}
    catch(DataAccessException e){throw BusinessException.conflict("REPORT_ALREADY_OPEN","You already have an open report for this item");}
  }

  @Transactional(readOnly=true)
  public List<Map<String,Object>> reportQueue(AuthenticatedActor actor,String status,int limit,int offset) {
    permissions.requireAdmin(actor);
    String normalized=status==null||status.isBlank()?null:status.trim().toUpperCase(java.util.Locale.ROOT);
    if(normalized!=null&&!List.of("OPEN","RESOLVED","REJECTED").contains(normalized))throw BusinessException.badRequest("INVALID_REPORT_STATUS","Unsupported report status");
    return repo.reportQueue(normalized,pageSize(limit),Math.max(0,offset));
  }

  @Transactional
  public void decideReport(AuthenticatedActor actor,UUID id,Map<String,Object> body) {
    permissions.requireAdmin(actor);
    String status=RequestValues.requiredText(body,"status",16).toUpperCase(java.util.Locale.ROOT);
    if(!List.of("RESOLVED","REJECTED").contains(status))throw BusinessException.badRequest("INVALID_REPORT_DECISION","Decision must be RESOLVED or REJECTED");
    String reason=RequestValues.requiredText(body,"decisionReason",2000);
    boolean hide=RequestValues.bool(body,"hideTarget",false);
    try{if(repo.decideReport(id,actor.userId(),status,reason,hide)!=1)throw BusinessException.conflict("REPORT_NOT_OPEN","Only open reports can be decided");}
    catch(EmptyResultDataAccessException e){throw BusinessException.notFound("REPORT_NOT_FOUND","Course feedback report was not found");}
  }

  private void requirePublicCourse(UUID courseId){if(!repo.publicCourse(courseId))throw BusinessException.notFound("COURSE_NOT_FOUND","Published course was not found");}
  private void requireEnrolled(UUID courseId,UUID learner){if(!repo.eligibleEnrollment(courseId,learner))throw BusinessException.forbidden("COURSE_ENROLLMENT_REQUIRED","Enroll in this course before posting a review or comment");}
  private int pageSize(int limit){return Math.max(1,Math.min(100,limit));}
}

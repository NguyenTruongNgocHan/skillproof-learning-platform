package com.skillproof.backend.quiz.infrastructure;

import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class AssessmentResultJdbcRepository {
  private final JdbcTemplate jdbc;
  public AssessmentResultJdbcRepository(JdbcTemplate jdbc){this.jdbc=jdbc;}
  public void finalizeAttempt(UUID attempt){
    Map<String,Object> row=jdbc.queryForMap("select aa.assessment_id,aa.score_percent quiz_score,aa.status attempt_status,a.pass_percent from assessment_attempt aa join assessment a on a.id=aa.assessment_id where aa.id=? for update",attempt);
    if("IN_PROGRESS".equals(row.get("attempt_status")))return;
    Integer configured=jdbc.queryForObject("select count(*) from assessment_assignment where assessment_id=?",Integer.class,row.get("assessment_id"));
    Integer submitted=jdbc.queryForObject("select count(*) from assessment_attempt_submission where assessment_attempt_id=?",Integer.class,attempt);
    if(configured==null||submitted==null||!configured.equals(submitted))return;
    Integer pending=jdbc.queryForObject("select count(*) from assessment_attempt_submission aas join assignment_submission s on s.id=aas.assignment_submission_id where aas.assessment_attempt_id=? and s.status<>'GRADED'",Integer.class,attempt);
    if(pending!=null&&pending>0)return;
    Double quizWeight=jdbc.queryForObject("select coalesce(sum(points),0) from assessment_question where assessment_id=?",Double.class,row.get("assessment_id"));
    Double quizScore=row.get("quiz_score") instanceof Number n?n.doubleValue():null;
    double totalWeight=quizWeight==null?0:quizWeight;
    double earned=totalWeight*(quizScore==null?0:quizScore)/100d;
    Double assignmentAverage=jdbc.queryForObject("select avg(s.score_percent) from assessment_attempt_submission aas join assignment_submission s on s.id=aas.assignment_submission_id where aas.assessment_attempt_id=?",Double.class,attempt);
    if(configured>0&&assignmentAverage!=null){earned+=assignmentAverage*configured;totalWeight+=100d*configured;}
    double finalPercent=totalWeight==0?0:earned*100d/totalWeight;
    boolean passed=finalPercent>=((Number)row.get("pass_percent")).doubleValue();
    // Regrade of a final written assignment must be allowed to recalculate a
    // previously terminal result. Certificate issuance is guarded separately
    // by the regrade use case; the grade event remains the immutable audit log.
    jdbc.update("update assessment_attempt set status=?,score_percent=?,completed_at=now() where id=? and status in('SUBMITTED','PASSED','FAILED')",passed?"PASSED":"FAILED",finalPercent,attempt);
  }
}

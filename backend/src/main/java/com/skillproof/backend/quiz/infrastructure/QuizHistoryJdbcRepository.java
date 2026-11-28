package com.skillproof.backend.quiz.infrastructure;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/** Read models for learner-visible quiz and final assessment history. */
@Repository
public class QuizHistoryJdbcRepository {
  private final JdbcTemplate jdbc;

  public QuizHistoryJdbcRepository(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  public UUID enrollmentLearner(UUID enrollmentId) {
    return jdbc.queryForObject("select learner_id from enrollment where id=?", UUID.class, enrollmentId);
  }

  public List<Map<String,Object>> assessmentAttempts(UUID enrollmentId) {
    return jdbc.queryForList("""
        select aa.id attempt_id,aa.assessment_id,a.title assessment_title,aa.attempt_no,aa.status,
               aa.score_percent,aa.started_at,aa.submitted_at,aa.completed_at,
               coalesce((select jsonb_agg(jsonb_build_object(
                   'questionVersionId',q.question_version_id,
                   'stem',qv.stem,'difficulty',qv.difficulty,'explanation',qv.explanation,
                   'answer',q.answer_snapshot,
                   'isCorrect',q.is_correct,
                   'pointsAwarded',q.points_awarded,
                   'options',(select coalesce(jsonb_agg(jsonb_build_object('id',o.id,'position',o.position,'body',o.body,'isCorrect',o.is_correct) order by o.position),'[]'::jsonb) from question_option o where o.question_version_id=aq.question_version_id)) order by aq.position)
                   from assessment_question aq join question_version qv on qv.id=aq.question_version_id left join assessment_attempt_question q on q.attempt_id=aa.id and q.question_version_id=aq.question_version_id where aq.assessment_id=aa.assessment_id),'[]'::jsonb) answers,
               coalesce((select jsonb_agg(jsonb_build_object(
                   'assignmentId',s.assignment_id,'submissionId',s.assignment_submission_id,'answerText',sub.answer_text,
                   'status',sub.status,'scorePercent',sub.score_percent,'passed',sub.passed,
                   'feedback',sub.feedback,'submittedAt',sub.submitted_at,'gradedAt',sub.graded_at,
                   'attachments',(select coalesce(jsonb_agg(jsonb_build_object('mediaAssetId',sm.media_asset_id,'filename',ma.original_filename,'mediaType',ma.media_type) order by sm.position),'[]'::jsonb) from assignment_submission_media sm join media_asset ma on ma.id=sm.media_asset_id where sm.submission_id=sub.id))
                   order by ax.position)
                   from assessment_attempt_submission s join assessment_assignment ax on ax.assessment_id=aa.assessment_id and ax.assignment_id=s.assignment_id join assignment_submission sub on sub.id=s.assignment_submission_id
                   where s.assessment_attempt_id=aa.id),'[]'::jsonb) assignment_submissions
        from assessment_attempt aa join assessment a on a.id=aa.assessment_id
        where aa.enrollment_id=? and aa.status<>'IN_PROGRESS' order by aa.started_at desc,aa.attempt_no desc
        """, enrollmentId);
  }

  public List<Map<String,Object>> lessonQuizAttempts(UUID enrollmentId) {
    return jdbc.queryForList("""
        select qa.id attempt_id,qa.lesson_quiz_id,q.title quiz_title,qa.attempt_no,qa.status,
               qa.score_percent,qa.started_at,qa.submitted_at,
               coalesce((select jsonb_agg(jsonb_build_object(
                   'questionVersionId',a.question_version_id,
                   'stem',qv.stem,'difficulty',qv.difficulty,'explanation',qv.explanation,
                   'answer',a.answer_snapshot,
                   'isCorrect',a.is_correct,
                   'pointsAwarded',a.points_awarded,
                   'options',(select coalesce(jsonb_agg(jsonb_build_object('id',o.id,'position',o.position,'body',o.body,'isCorrect',o.is_correct) order by o.position),'[]'::jsonb) from question_option o where o.question_version_id=lqq.question_version_id)) order by lqq.position)
                   from lesson_quiz_question lqq join question_version qv on qv.id=lqq.question_version_id left join lesson_quiz_attempt_answer a on a.attempt_id=qa.id and a.question_version_id=lqq.question_version_id where lqq.lesson_quiz_id=qa.lesson_quiz_id),'[]'::jsonb) answers
        from lesson_quiz_attempt qa join lesson_quiz q on q.id=qa.lesson_quiz_id
        where qa.enrollment_id=? and qa.status<>'IN_PROGRESS' order by qa.started_at desc,qa.attempt_no desc
        """, enrollmentId);
  }
}

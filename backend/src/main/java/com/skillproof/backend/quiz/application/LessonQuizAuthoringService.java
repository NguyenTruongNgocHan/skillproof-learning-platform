package com.skillproof.backend.quiz.application;

import com.skillproof.backend.common.application.RequestValues;
import com.skillproof.backend.common.domain.BusinessException;
import com.skillproof.backend.identity.domain.AuthenticatedActor;
import com.skillproof.backend.organization.application.PermissionService;
import com.skillproof.backend.organization.domain.CoursePermission;
import com.skillproof.backend.quiz.infrastructure.QuizJdbcRepository;
import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Authoring operations for quizzes embedded in course lessons. */
@Service
public class LessonQuizAuthoringService {
  private final QuizJdbcRepository repository;
  private final PermissionService permissions;

  public LessonQuizAuthoringService(QuizJdbcRepository repository, PermissionService permissions) {
    this.repository = repository;
    this.permissions = permissions;
  }

  @Transactional
  public UUID create(AuthenticatedActor actor, UUID lessonId, Map<String, Object> body) {
    Map<String, Object> lesson = repository.lessonContext(lessonId);
    permissions.requireCoursePermission(actor, (UUID) lesson.get("course_id"), CoursePermission.EDIT);
    repository.ensureEditableLesson(lessonId);
    double passPercent = RequestValues.decimal(body, "passPercent", BigDecimal.valueOf(70),
        BigDecimal.ZERO, BigDecimal.valueOf(100)).doubleValue();
    return repository.createLessonQuiz(lessonId, RequestValues.requiredText(body, "title", 200),
        passPercent, nullableInt(body, "maxAttempts"));
  }

  @Transactional
  public void addQuestion(AuthenticatedActor actor, UUID quizId, Map<String, Object> body) {
    Map<String, Object> quiz = repository.quizContext(quizId);
    permissions.requireCoursePermission(actor, (UUID) quiz.get("course_id"), CoursePermission.EDIT);
    repository.ensureEditableQuiz(quizId);
    UUID questionVersionId = RequestValues.uuid(body, "questionVersionId", true);
    if (!repository.canUseQuestionVersion(questionVersionId, actor.userId())) {
      throw BusinessException.forbidden("QUESTION_VERSION_NOT_USABLE",
          "Question version must be approved and public or owned by you");
    }
    int position = (int) RequestValues.longValue(body, "position", 1, 1, Integer.MAX_VALUE);
    double points = RequestValues.decimal(body, "points", BigDecimal.ONE,
        BigDecimal.valueOf(.01), BigDecimal.valueOf(100000)).doubleValue();
    repository.linkLessonQuestion(quizId, questionVersionId, position, points);
  }

  @Transactional
  public void update(AuthenticatedActor actor,UUID quizId,Map<String,Object> body) {
    Map<String,Object> quiz=repository.quizContext(quizId);
    permissions.requireCoursePermission(actor,(UUID)quiz.get("course_id"),CoursePermission.EDIT);
    repository.ensureEditableQuiz(quizId);
    double passPercent=RequestValues.decimal(body,"passPercent",BigDecimal.valueOf(70),BigDecimal.ZERO,BigDecimal.valueOf(100)).doubleValue();
    repository.updateLessonQuiz(quizId,RequestValues.requiredText(body,"title",200),passPercent,nullableInt(body,"maxAttempts"));
  }

  @Transactional
  public void delete(AuthenticatedActor actor,UUID quizId) {
    Map<String,Object> quiz=repository.quizContext(quizId);
    permissions.requireCoursePermission(actor,(UUID)quiz.get("course_id"),CoursePermission.EDIT);
    repository.ensureEditableQuiz(quizId);
    if(!repository.lessonHasOtherContent(quizId))throw BusinessException.conflict("LESSON_CONTENT_REQUIRED","A lesson must retain at least one resource, quiz, or assignment");
    repository.deleteLessonQuiz(quizId);
  }

  @Transactional
  public void removeQuestion(AuthenticatedActor actor,UUID quizId,UUID questionVersionId) {
    Map<String,Object> quiz=repository.quizContext(quizId);
    permissions.requireCoursePermission(actor,(UUID)quiz.get("course_id"),CoursePermission.EDIT);
    repository.ensureEditableQuiz(quizId);
    repository.unlinkLessonQuestion(quizId,questionVersionId);
  }

  private Integer nullableInt(Map<String, Object> body, String key) {
    long value = RequestValues.longValue(body, key, -1, 1, 1000);
    return value == -1 ? null : (int) value;
  }
}

package com.skillproof.backend.course.infrastructure;

import com.skillproof.backend.assignment.application.AssignmentAuthoringService;
import com.skillproof.backend.course.contract.LessonAssignmentCreation;
import com.skillproof.backend.course.contract.LessonQuizCreation;
import com.skillproof.backend.identity.domain.AuthenticatedActor;
import com.skillproof.backend.quiz.application.LessonQuizAuthoringService;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Component;

/** Adapts course authoring to the quiz and assignment bounded contexts. */
@Component
public class CourseContentCreationAdapter implements LessonQuizCreation, LessonAssignmentCreation {
  private final LessonQuizAuthoringService quizzes;
  private final AssignmentAuthoringService assignments;

  public CourseContentCreationAdapter(LessonQuizAuthoringService quizzes, AssignmentAuthoringService assignments) {
    this.quizzes = quizzes;
    this.assignments = assignments;
  }

  @Override
  public UUID createLessonQuiz(AuthenticatedActor actor, UUID lessonId, Map<String, Object> definition) {
    return quizzes.create(actor, lessonId, definition);
  }

  @Override
  public UUID createLessonAssignment(AuthenticatedActor actor, UUID courseVersionId, UUID lessonId,
      Map<String, Object> definition) {
    Map<String, Object> input = new LinkedHashMap<>(definition);
    input.put("lessonId", lessonId);
    return assignments.create(actor, courseVersionId, input);
  }
}

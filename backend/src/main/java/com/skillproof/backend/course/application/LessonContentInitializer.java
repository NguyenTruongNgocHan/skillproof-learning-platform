package com.skillproof.backend.course.application;

import com.skillproof.backend.course.contract.LessonAssignmentCreation;
import com.skillproof.backend.course.contract.LessonQuizCreation;
import com.skillproof.backend.identity.domain.AuthenticatedActor;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Component;

/** Creates the first lesson content in the same transaction as the lesson row. */
@Component
public class LessonContentInitializer {
  private final LessonQuizCreation quizzes;
  private final LessonAssignmentCreation assignments;

  public LessonContentInitializer(LessonQuizCreation quizzes, LessonAssignmentCreation assignments) {
    this.quizzes = quizzes;
    this.assignments = assignments;
  }

  public Map<String, Object> initialize(AuthenticatedActor actor, UUID lessonId,
      UUID courseVersionId, Map<String, Object> body) {
    Map<String, Object> created = new LinkedHashMap<>();
    Object quizValue = body.get("initialQuiz");
    if (quizValue != null) {
      Map<String, Object> quiz = object(quizValue, "initialQuiz");
      created.put("quizId", quizzes.createLessonQuiz(actor, lessonId, quiz));
    }
    Object assignmentValue = body.get("initialAssignment");
    if (assignmentValue != null) {
      Map<String, Object> assignment = new LinkedHashMap<>(object(assignmentValue, "initialAssignment"));
      assignment.put("lessonId", lessonId);
      created.put("assignmentId", assignments.createLessonAssignment(actor, courseVersionId, lessonId, assignment));
    }
    return created;
  }

  private Map<String, Object> object(Object value, String field) {
    if (!(value instanceof Map<?, ?> source)) {
      throw new IllegalArgumentException(field + " must be a JSON object");
    }
    Map<String, Object> result = new LinkedHashMap<>();
    source.forEach((key, item) -> {
      if (!(key instanceof String name)) throw new IllegalArgumentException(field + " has an invalid key");
      result.put(name, item);
    });
    return result;
  }
}

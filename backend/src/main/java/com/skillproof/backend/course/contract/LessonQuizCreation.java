package com.skillproof.backend.course.contract;

import com.skillproof.backend.identity.domain.AuthenticatedActor;
import java.util.Map;
import java.util.UUID;

/** Cross-module port for creating a lesson quiz inside the course authoring transaction. */
public interface LessonQuizCreation {
  UUID createLessonQuiz(AuthenticatedActor actor, UUID lessonId, Map<String, Object> definition);
}

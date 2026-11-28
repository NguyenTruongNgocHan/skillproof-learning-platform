package com.skillproof.backend.course.contract;

import com.skillproof.backend.identity.domain.AuthenticatedActor;
import java.util.Map;
import java.util.UUID;

/** Cross-module port for creating an essay assignment as initial lesson content. */
public interface LessonAssignmentCreation {
  UUID createLessonAssignment(AuthenticatedActor actor, UUID courseVersionId, UUID lessonId,
      Map<String, Object> definition);
}

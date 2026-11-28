package com.skillproof.backend.question.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.skillproof.backend.identity.domain.AccountStatus;
import com.skillproof.backend.identity.domain.AuthenticatedActor;
import com.skillproof.backend.identity.domain.UserRole;
import com.skillproof.backend.motivation.application.MotivationService;
import com.skillproof.backend.organization.application.PermissionService;
import com.skillproof.backend.question.infrastructure.QuestionJdbcRepository;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class QuestionServiceTest {
  private final QuestionJdbcRepository repository = mock(QuestionJdbcRepository.class);
  private final PermissionService permissions = mock(PermissionService.class);
  private final MotivationService motivation = mock(MotivationService.class);
  private final QuestionService service = new QuestionService(repository, permissions, motivation);

  @Test
  void courseQuizQuestionIsForcedPrivateAndScopedAtReviewSource() {
    UUID adminId = UUID.randomUUID();
    UUID courseId = UUID.randomUUID();
    UUID quizId = UUID.randomUUID();
    UUID skillId = UUID.randomUUID();
    UUID contributionId = UUID.randomUUID();
    when(repository.courseForQuiz(quizId)).thenReturn(courseId);
    when(repository.activeSkill(skillId)).thenReturn(true);
    when(repository.createContribution(eq(adminId), eq("COURSE_QUIZ"), eq(quizId), eq(null),
        eq("PRIVATE"), eq("Question stem"), eq("Because"), eq("MEDIUM"), any(), eq(List.of(skillId))))
        .thenReturn(contributionId);

    UUID actual = service.contribute(actor(adminId, UserRole.ADMIN), Map.of(
        "sourceType", "COURSE_QUIZ",
        "sourceId", quizId.toString(),
        "visibility", "PUBLIC",
        "skillIds", List.of(skillId.toString()),
        "difficulty", "MEDIUM",
        "stem", "Question stem",
        "explanation", "Because",
        "options", List.of(
            Map.of("body", "Correct", "isCorrect", true),
            Map.of("body", "Incorrect", "isCorrect", false))));

    assertEquals(contributionId, actual);
    verify(repository).createContribution(eq(adminId), eq("COURSE_QUIZ"), eq(quizId), eq(null),
        eq("PRIVATE"), eq("Question stem"), eq("Because"), eq("MEDIUM"), any(), eq(List.of(skillId)));
  }

  @Test
  void publicContributionRecordsSimilarExistingPublicQuestionsForAdminReview() {
    UUID learnerId = UUID.randomUUID();
    UUID skillId = UUID.randomUUID();
    UUID contributionId = UUID.randomUUID();
    UUID itemId = UUID.randomUUID();
    UUID existingQuestionId = UUID.randomUUID();
    UUID existingVersionId = UUID.randomUUID();
    when(repository.activeSkill(skillId)).thenReturn(true);
    when(repository.createContribution(eq(learnerId), eq("DIRECT"), eq(null), eq(null),
        eq("PUBLIC"), eq("What is a reusable immutable question version?"), eq("A pinned snapshot."),
        eq("MEDIUM"), any(), eq(List.of(skillId)))).thenReturn(contributionId);
    when(repository.contributionItemId(contributionId)).thenReturn(itemId);
    when(repository.duplicateCandidates(any(), eq("MEDIUM"), eq(List.of(skillId)))).thenReturn(List.of(
        Map.of("question_id", existingQuestionId, "question_version_id", existingVersionId,
            "stem", "What is a reusable immutable question version?", "difficulty", "MEDIUM",
            "skill_ids", skillId.toString())));
    when(repository.hasDuplicateCandidates(itemId)).thenReturn(true);

    UUID actual = service.contribute(actor(learnerId, UserRole.LEARNER), Map.of(
        "sourceType", "DIRECT",
        "visibility", "PUBLIC",
        "skillIds", List.of(skillId.toString()),
        "difficulty", "MEDIUM",
        "stem", "What is a reusable immutable question version?",
        "explanation", "A pinned snapshot.",
        "options", List.of(
            Map.of("body", "A pinned snapshot", "isCorrect", true),
            Map.of("body", "A mutable overwrite", "isCorrect", false))));

    assertEquals(contributionId, actual);
    verify(repository).recordDuplicateCandidate(eq(itemId), eq(existingQuestionId), eq(existingVersionId),
        eq(1.0), eq(Set.of(skillId.toString())), eq(Set.of("what", "is", "reusable", "immutable", "question", "version")), eq(true));
    verify(repository).setDuplicateCheckResult(itemId, true);
  }

  private AuthenticatedActor actor(UUID id, UserRole role) {
    return new AuthenticatedActor(id, null, "actor@example.test", role, AccountStatus.ACTIVE);
  }
}

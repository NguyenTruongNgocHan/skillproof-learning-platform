package com.skillproof.backend.battle.application;

import com.skillproof.backend.battle.infrastructure.BattleJdbcRepository;
import com.skillproof.backend.common.application.RequestValues;
import com.skillproof.backend.common.domain.BusinessException;
import com.skillproof.backend.identity.application.LearningAccountPolicy;
import com.skillproof.backend.identity.domain.AuthenticatedActor;
import com.skillproof.backend.motivation.application.MotivationService;
import com.skillproof.backend.motivation.domain.MotivationEventType;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Enforces the learning and result rules around skill-scoped realtime battles. */
@Service
public class BattleService {
  private static final Set<String> MODES = Set.of("RANKED", "CASUAL", "PRACTICE");
  private final BattleJdbcRepository repository;
  private final MotivationService motivation;

  public BattleService(BattleJdbcRepository repository, MotivationService motivation) {
    this.repository = repository;
    this.motivation = motivation;
  }

  @Transactional
  public Map<String, Object> enqueue(AuthenticatedActor actor, Map<String, Object> body) {
    requireLearner(actor);
    String mode = String.valueOf(body.getOrDefault("mode", "RANKED")).trim().toUpperCase(Locale.ROOT);
    if (!MODES.contains(mode)) {
      throw BusinessException.badRequest("INVALID_BATTLE_MODE", "Unsupported battle mode");
    }
    UUID skillId = RequestValues.uuid(body, "skillId", true);
    if (!repository.activeSkill(skillId)) {
      throw BusinessException.badRequest("SKILL_NOT_AVAILABLE", "Select an active platform skill");
    }
    if (!repository.activeBattles(actor.userId()).isEmpty()) {
      throw BusinessException.conflict("BATTLE_ALREADY_ACTIVE", "Finish or reconnect to the current battle first");
    }
    if (!repository.activeQueue(actor.userId()).isEmpty()) {
      throw BusinessException.conflict("BATTLE_QUEUE_ALREADY_ACTIVE", "Cancel or reconnect to the current matchmaking entry first");
    }

    double currentRating = repository.currentRating(actor.userId(), skillId);
    UUID entryId;
    try {
      entryId = repository.enqueue(actor.userId(), skillId, currentRating, mode);
    } catch (org.springframework.dao.DuplicateKeyException exception) {
      throw BusinessException.conflict("BATTLE_QUEUE_ALREADY_ACTIVE", "A matchmaking entry is already active");
    }
    return "PRACTICE".equals(mode)
        ? repository.createPractice(actor.userId(), skillId, entryId)
        : repository.match(actor.userId(), entryId, skillId, mode);
  }

  @Transactional(readOnly = true)
  public Map<String, Object> queueEntry(AuthenticatedActor actor, UUID id) {
    requireLearner(actor);
    try {
      return repository.queueEntry(actor.userId(), id);
    } catch (org.springframework.dao.EmptyResultDataAccessException exception) {
      throw BusinessException.notFound("BATTLE_QUEUE_ENTRY_NOT_FOUND", "Queue entry does not exist");
    }
  }

  @Transactional(readOnly = true)
  public Map<String, Object> state(AuthenticatedActor actor, UUID battleId) {
    requireLearner(actor);
    requireParticipant(actor, battleId);
    Map<String, Object> state;
    try {
      state = new LinkedHashMap<>(repository.battle(battleId));
    } catch (org.springframework.dao.EmptyResultDataAccessException exception) {
      throw BusinessException.notFound("BATTLE_NOT_FOUND", "Battle does not exist");
    }
    state.put("questions", repository.questionSet(battleId));
    state.put("participants", repository.participants(battleId));
    state.put("myAnswers", repository.answersByUser(battleId, actor.userId()));
    return state;
  }

  @Transactional
  public Map<String, Object> ready(AuthenticatedActor actor, UUID battleId) {
    requireLearner(actor);
    requireParticipant(actor, battleId);
    boolean started = repository.ready(battleId, actor.userId());
    Map<String, Object> state = state(actor, battleId);
    state.put("allParticipantsReady", started);
    return state;
  }

  @Transactional
  public void heartbeat(AuthenticatedActor actor) {
    repository.touch(actor.userId());
  }

  @Transactional
  public void disconnected(AuthenticatedActor actor) {
    repository.disconnected(actor.userId());
  }

  @Transactional(readOnly = true)
  public List<Map<String, Object>> activeBattles(AuthenticatedActor actor) {
    requireLearner(actor);
    return repository.activeBattles(actor.userId());
  }

  @Transactional(readOnly = true)
  public List<Map<String, Object>> activeQueue(AuthenticatedActor actor) {
    requireLearner(actor);
    return repository.activeQueue(actor.userId());
  }

  @Transactional
  public void answer(AuthenticatedActor actor, UUID battleId, UUID battleQuestionId,
      Map<String, Object> body) {
    requireLearner(actor);
    requireParticipant(actor, battleId);
    if (!repository.questionBelongsToBattle(battleId, battleQuestionId)) {
      throw BusinessException.notFound("BATTLE_QUESTION_NOT_FOUND", "Question does not belong to this battle");
    }
    if (!"IN_PROGRESS".equals(repository.lockBattle(battleId).get("status"))) {
      throw BusinessException.conflict("BATTLE_NOT_ACTIVE", "Battle is not active");
    }

    List<UUID> selected = uuidList(body.get("selectedOptionIds"));
    if (selected.isEmpty()) {
      throw BusinessException.badRequest("ANSWER_REQUIRED", "Select at least one answer option");
    }
    if (new HashSet<>(selected).size() != selected.size()) {
      throw BusinessException.badRequest("DUPLICATE_SELECTED_OPTION", "An answer option may only be selected once");
    }
    UUID questionVersionId = repository.questionVersion(battleQuestionId);
    List<UUID> correct = repository.correctOptions(questionVersionId);
    if (correct.isEmpty()) {
      throw BusinessException.conflict("BATTLE_QUESTION_INVALID", "This question has no valid answer key");
    }
    for (UUID optionId : selected) {
      if (!repository.optionBelongs(questionVersionId, optionId)) {
        throw BusinessException.badRequest("OPTION_NOT_IN_QUESTION", "Selected option is not part of this question");
      }
    }
    int responseMs = (int) RequestValues.longValue(body, "responseMs", 0, 0, 3_600_000);
    repository.answer(battleQuestionId, actor.userId(), selected,
        new HashSet<>(selected).equals(new HashSet<>(correct)), responseMs);
  }

  @Transactional
  public Map<String, Object> finish(AuthenticatedActor actor, UUID battleId) {
    requireLearner(actor);
    requireParticipant(actor, battleId);
    Map<String, Object> battle = repository.lockBattle(battleId);
    if (!"IN_PROGRESS".equals(battle.get("status"))) {
      throw BusinessException.conflict("BATTLE_NOT_ACTIVE", "Battle is not active");
    }
    if (!repository.hasAnsweredAll(battleId)) {
      return Map.of("status", "WAITING_FOR_OPPONENT", "battleId", battleId);
    }

    List<Map<String, Object>> scores = repository.scores(battleId);
    boolean practice = "PRACTICE".equals(battle.get("mode"));
    if (practice ? scores.size() != 1 : scores.size() != 2) {
      throw BusinessException.conflict("BATTLE_PARTICIPANT_COUNT", "Battle participant count is invalid");
    }
    UUID skillId = (UUID) battle.get("skill_id");
    Map<UUID, Double> beforeByUser = new LinkedHashMap<>();
    for (Map<String, Object> score : scores) {
      UUID userId = (UUID) score.get("user_id");
      beforeByUser.put(userId, repository.currentRating(userId, skillId));
    }

    double firstScore = number(scores.getFirst().get("score"));
    double secondScore = scores.size() > 1 ? number(scores.get(1).get("score")) : firstScore;
    List<Map<String, Object>> results = new ArrayList<>();
    for (int index = 0; index < scores.size(); index++) {
      Map<String, Object> row = scores.get(index);
      UUID userId = (UUID) row.get("user_id");
      String outcome = scores.size() == 1 || Double.compare(firstScore, secondScore) == 0
          ? "DRAW" : ((index == 0) == (firstScore > secondScore) ? "WIN" : "LOSS");
      row.put("outcome", outcome);
      row.put("userId", userId);
      results.add(Map.of("userId", userId, "score", row.get("score"), "outcome", outcome));

      if ("RANKED".equals(battle.get("mode"))) {
        UUID opponentId = (UUID) scores.get(1 - index).get("user_id");
        double before = beforeByUser.get(userId);
        double opponentBefore = beforeByUser.get(opponentId);
        double expected = 1d / (1d + Math.pow(10d, (opponentBefore - before) / 400d));
        double actual = "WIN".equals(outcome) ? 1d : "DRAW".equals(outcome) ? .5d : 0d;
        double after = Math.max(0d, before + 32d * (actual - expected));
        repository.rating(battleId, skillId, userId, before, after, outcome);
      }
      motivation.awardForEvent(userId, MotivationEventType.BATTLE_PARTICIPATED,
          "BATTLE", battleId, Instant.now());
      if ("WIN".equals(outcome)) {
        motivation.awardForEvent(userId, MotivationEventType.BATTLE_WON,
            "BATTLE", battleId, Instant.now());
      }
    }
    repository.finish(battleId, scores);
    return Map.of("battleId", battleId, "status", "COMPLETED", "results", results);
  }

  @Transactional
  public void cancel(AuthenticatedActor actor, UUID queueEntryId) {
    requireLearner(actor);
    Map<String, Object> queue = queueEntry(actor, queueEntryId);
    if (!"QUEUED".equals(queue.get("status"))) {
      throw BusinessException.conflict("BATTLE_QUEUE_CLOSED", "Queue entry is no longer waiting for a match");
    }
    repository.cancelQueue(actor.userId(), queueEntryId);
  }

  private void requireParticipant(AuthenticatedActor actor, UUID battleId) {
    if (repository.participant(battleId, actor.userId()) == null) {
      throw BusinessException.forbidden("BATTLE_PARTICIPANT_REQUIRED", "Only participants may access this battle");
    }
  }

  private List<UUID> uuidList(Object raw) {
    if (!(raw instanceof List<?> values)) {
      throw BusinessException.badRequest("OPTIONS_REQUIRED", "selectedOptionIds must be an array");
    }
    try {
      return values.stream().map(value -> UUID.fromString(String.valueOf(value))).toList();
    } catch (RuntimeException exception) {
      throw BusinessException.badRequest("INVALID_OPTION_ID", "Answer contains an invalid option ID");
    }
  }

  private double number(Object value) {
    return value instanceof Number number ? number.doubleValue() : 0d;
  }

  private void requireLearner(AuthenticatedActor actor) {
    LearningAccountPolicy.requireLearningCapability(actor);
  }
}

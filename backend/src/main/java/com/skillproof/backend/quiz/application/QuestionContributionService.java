package com.skillproof.backend.quiz.application;

import static com.skillproof.backend.common.feature.FeatureSupport.*;

import com.skillproof.backend.common.exception.BadRequestException;
import com.skillproof.backend.common.exception.NotFoundException;
import com.skillproof.backend.identity.contract.IdentityAccessQuery;
import com.skillproof.backend.motivation.MotivationService;
import java.text.Normalizer;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

@Service
public class QuestionContributionService {
  public enum Status { PENDING, APPROVED, REJECTED, DUPLICATE }

  public record Option(String body, boolean correct) {}

  public record Submission(UUID skillId, int difficulty, String stem, List<Option> options,
      String explanation) {}

  public record Review(Status status, String reason, boolean battleAllowed) {}

  public record Warning(String code, UUID candidateId, String candidateStem, double similarity) {}

  public record ReviewDetail(Map<String, Object> contribution, List<Warning> warnings) {}

  private static final int PAGE_SIZE = 20;
  private final JdbcTemplate db;
  private final IdentityAccessQuery users;
  private final ObjectMapper json;
  private final double similarityThreshold;
  private final MotivationService motivation;
  private static final UUID SHARED_BANK = UUID.fromString("9a1642b3-de78-46ab-b014-89fb42be52c9");

  public QuestionContributionService(JdbcTemplate db, IdentityAccessQuery users, ObjectMapper json,
      MotivationService motivation,
      @Value("${skillproof.questions.duplicate-threshold:0.7}") double similarityThreshold) {
    if (!(similarityThreshold > 0 && similarityThreshold <= 1)) {
      throw new IllegalArgumentException("Invalid duplicate similarity threshold");
    }
    this.db = db;
    this.users = users;
    this.json = json;
    this.motivation = motivation;
    this.similarityThreshold = similarityThreshold;
  }

  @Transactional
  public Map<String, Object> submit(UUID actor, Submission input) {
    allow(users.isActiveLearner(actor));
    if (input == null || input.skillId() == null || input.difficulty() < 1
        || input.difficulty() > 5 || input.options() == null
        || input.options().size() < 2 || input.options().size() > 8
        || input.options().stream().anyMatch(o -> o == null)
        || input.options().stream().filter(Option::correct).count() != 1) {
      throw new BadRequestException("QUESTION_CONTRIBUTION_INVALID",
          "Provide an active skill, difficulty from 1 to 5 and exactly one correct option");
    }
    String stem = text(input.stem(), 2000);
    String normalized = normalize(stem);
    if (normalized.isEmpty()) {
      throw new BadRequestException("QUESTION_STEM_INVALID", "Provide a searchable question stem");
    }
    List<Option> options = input.options().stream()
        .map(option -> new Option(text(option.body(), 1000), option.correct())).toList();
    String explanation = input.explanation() == null ? "" : input.explanation().trim();
    if (explanation.length() > 4000) {
      throw new BadRequestException("QUESTION_EXPLANATION_INVALID", "Explanation exceeds 4000 characters");
    }
    UUID id = UUID.randomUUID();
    int inserted = db.update("""
        INSERT INTO question_contribution(
            id, contributor_id, skill_id, difficulty, stem, normalized_stem, options, explanation)
        SELECT ?, ?, id, ?, ?, ?, CAST(? AS jsonb), ? FROM skill WHERE id = ? AND active
        """, id, actor, input.difficulty(), stem, normalized, json.writeValueAsString(options),
        explanation, input.skillId());
    check(inserted == 1, "SKILL_UNAVAILABLE");
    return find(id);
  }

  public List<Map<String, Object>> mine(UUID actor, int page) {
    allow(users.isActiveLearner(actor));
    return db.queryForList("""
        SELECT id, skill_id, difficulty, stem, options::text AS options_json, explanation,
            status, review_reason, created_at, reviewed_at, source_revision_id, battle_allowed
        FROM question_contribution WHERE contributor_id = ?
        ORDER BY created_at DESC, id LIMIT ? OFFSET ?
        """, actor, PAGE_SIZE, Math.max(0L, page) * PAGE_SIZE);
  }

  public List<Map<String, Object>> queue(UUID actor, Status status, UUID skill, Integer difficulty,
      int page) {
    allow(users.isActiveAdmin(actor));
    return db.queryForList("""
        SELECT id, contributor_id, skill_id, difficulty, stem, status, created_at, source_revision_id
        FROM question_contribution WHERE status = ?
            AND (CAST(? AS uuid) IS NULL OR skill_id = ?)
            AND (CAST(? AS integer) IS NULL OR difficulty = ?)
        ORDER BY created_at, id LIMIT ? OFFSET ?
        """, status.name(), skill, skill, difficulty, difficulty, PAGE_SIZE,
        Math.max(0L, page) * PAGE_SIZE);
  }

  public ReviewDetail detail(UUID actor, UUID id) {
    allow(users.isActiveAdmin(actor));
    var entry = find(id);
    String stem = (String) entry.get("normalized_stem");
    var candidates = db.queryForList("""
        SELECT id, stem, normalized_stem, options::text AS options_json
        FROM question_contribution
        WHERE id <> ? AND status IN ('PENDING','APPROVED')
          AND (normalized_stem = ? OR (skill_id = ? AND abs(difficulty - ?) <= 1))
        ORDER BY (normalized_stem = ?) DESC, created_at DESC, id
        LIMIT 200
        """, id, stem, entry.get("skill_id"), entry.get("difficulty"), stem);
    List<Warning> warnings = candidates.stream()
        .map(candidate -> new Warning("POSSIBLE_QUESTION_DUPLICATE", id(candidate, "id"),
            (String) candidate.get("stem"), duplicateScore(stem, entry, candidate)))
        .filter(warning -> warning.similarity() >= similarityThreshold)
        .sorted(Comparator.comparingDouble(Warning::similarity).reversed())
        .limit(5)
        .toList();
    return new ReviewDetail(entry, warnings);
  }

  @Transactional
  public Map<String, Object> decide(UUID actor, UUID id, Review review) {
    allow(users.isActiveAdmin(actor));
    if (review == null || review.status() == null || review.status() == Status.PENDING) {
      throw new BadRequestException("QUESTION_REVIEW_INVALID", "Provide a final review decision");
    }
    String reason = text(review.reason(), 1000);
    check(review.status() == Status.APPROVED || !review.battleAllowed(), "BATTLE_APPROVAL_REQUIRED");
    db.queryForList("SELECT id FROM question_contribution WHERE id = ? FOR UPDATE", id);
    var entry = find(id);
    if (!Status.PENDING.name().equals(entry.get("status"))) {
      check(review.status().name().equals(entry.get("status"))
          && actor.equals(entry.get("reviewer_id")) && reason.equals(entry.get("review_reason"))
          && review.battleAllowed() == Boolean.TRUE.equals(entry.get("battle_allowed")),
          "QUESTION_ALREADY_REVIEWED");
      return entry;
    }
    UUID revision = null;
    if (review.status() == Status.APPROVED) {
      revision = materialize(actor, entry);
      motivation.questionApproved(id(entry, "contributor_id"), id);
    }
    db.update("""
        UPDATE question_contribution SET status = ?, reviewer_id = ?, review_reason = ?,
            reviewed_at = now(), approved_revision_id = ?, battle_allowed = ?
        WHERE id = ?
        """, review.status().name(), actor, reason, revision, review.battleAllowed(), id);
    return find(id);
  }

  private UUID materialize(UUID admin, Map<String, Object> entry) {
    db.update("""
        INSERT INTO question_bank(id, title, created_by, created_at)
        VALUES (?, 'SkillProof Shared Question Bank', ?, now()) ON CONFLICT (id) DO NOTHING
        """, SHARED_BANK, admin);
    UUID root = UUID.randomUUID();
    UUID revision = UUID.randomUUID();
    db.update("INSERT INTO question(id, bank_id, created_at) VALUES (?, ?, now())",
        root, SHARED_BANK);
    db.update("""
        INSERT INTO question_version(id, question_id, version_no, stem, created_at)
        VALUES (?, ?, 1, ?, now())
        """, revision, root, entry.get("stem"));
    var options = db.queryForList("""
        SELECT value->>'body' AS body, (value->>'correct')::boolean AS correct
        FROM jsonb_array_elements(CAST(? AS jsonb)) WITH ORDINALITY AS option(value, position)
        ORDER BY position
        """, entry.get("options_json"));
    int position = 0;
    for (var option : options) {
      db.update("""
          INSERT INTO question_option(id, question_version_id, position, body, correct)
          VALUES (?, ?, ?, ?, ?)
          """, UUID.randomUUID(), revision, ++position, option.get("body"), option.get("correct"));
    }
    db.update("""
        INSERT INTO question_revision_detail(revision_id, state, skill_id, difficulty, explanation,
            created_by, updated_by, released_by, released_at)
        VALUES (?, 'RELEASED', ?, ?, ?, ?, ?, ?, now())
        """, revision, entry.get("skill_id"), entry.get("difficulty"), entry.get("explanation"),
        entry.get("contributor_id"), admin, admin);
    db.update("INSERT INTO question_active_revision(question_id, revision_id) VALUES (?, ?)",
        root, revision);
    return revision;
  }

  @Transactional
  public void importPublishedAssessment(UUID organizer, UUID assessment) {
    var questions = db.queryForList("""
        SELECT v.id, v.stem, d.skill_id, d.difficulty, d.explanation,
            (SELECT jsonb_agg(jsonb_build_object('body', o.body, 'correct', o.correct)
                ORDER BY o.position)::text FROM question_option o
                WHERE o.question_version_id = v.id) AS options_json
        FROM assessment_question aq JOIN question_version v ON v.id = aq.question_version_id
        JOIN question_revision_detail d ON d.revision_id = v.id AND d.state = 'RELEASED'
        JOIN skill s ON s.id = d.skill_id AND s.active
        JOIN assessment a ON a.id = aq.assessment_id
        WHERE aq.assessment_id = ? AND a.organization_id IS NOT NULL
            AND (SELECT count(*) FROM question_option o WHERE o.question_version_id = v.id) >= 2
            AND (SELECT count(*) FROM question_option o WHERE o.question_version_id = v.id AND o.correct) = 1
            AND (a.kind <> 'OFFICIAL' OR d.battle_enabled)
        """, assessment);
    for (var question : questions) {
      db.update("""
          INSERT INTO question_contribution(id, contributor_id, skill_id, difficulty, stem,
              normalized_stem, options, explanation, source_revision_id)
          VALUES (?, ?, ?, ?, ?, ?, CAST(? AS jsonb), ?, ?)
          ON CONFLICT (source_revision_id) DO NOTHING
          """, UUID.randomUUID(), organizer, question.get("skill_id"), question.get("difficulty"),
          question.get("stem"), normalize((String) question.get("stem")), question.get("options_json"),
          question.get("explanation"), question.get("id"));
    }
  }

  private Map<String, Object> find(UUID id) {
    return db.queryForList("""
        SELECT id, contributor_id, skill_id, difficulty, stem, normalized_stem,
            options::text AS options_json, explanation, status, reviewer_id,
            review_reason, reviewed_at, created_at, battle_allowed, source_revision_id, approved_revision_id
        FROM question_contribution WHERE id = ?
        """, id).stream().findFirst().orElseThrow(() ->
        new NotFoundException("QUESTION_CONTRIBUTION_NOT_FOUND", "Question contribution not found"));
  }

  private double duplicateScore(String stem, Map<String, Object> entry,
      Map<String, Object> candidate) {
    double stemScore = similarity(stem, (String) candidate.get("normalized_stem"));
    if (stemScore == 1) {
      return 1;
    }
    Set<String> answers = answerKeys((String) entry.get("options_json"));
    if (answers.equals(answerKeys((String) candidate.get("options_json")))) {
      return Math.min(1, stemScore + 0.15);
    }
    return stemScore;
  }

  private Set<String> answerKeys(String encoded) {
    Set<String> answers = new HashSet<>();
    for (var option : json.readTree(encoded)) {
      answers.add(normalize(option.path("body").asText()) + ":" + option.path("correct").asBoolean());
    }
    return answers;
  }

  static String normalize(String stem) {
    return Normalizer.normalize(stem, Normalizer.Form.NFKC).toLowerCase(Locale.ROOT)
        .replaceAll("[^\\p{L}\\p{N}\\p{M}]+", " ").trim();
  }

  static double similarity(String first, String second) {
    if (first.equals(second)) {
      return 1;
    }
    Set<String> left = new HashSet<>(Arrays.asList(first.split(" ")));
    Set<String> right = new HashSet<>(Arrays.asList(second.split(" ")));
    Set<String> intersection = new HashSet<>(left);
    intersection.retainAll(right);
    left.addAll(right);
    return (double) intersection.size() / left.size();
  }
}

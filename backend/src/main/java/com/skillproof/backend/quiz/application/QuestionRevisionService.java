package com.skillproof.backend.quiz.application;

import static com.skillproof.backend.common.feature.FeatureSupport.*;

import com.skillproof.backend.identity.contract.IdentityAccessQuery;
import com.skillproof.backend.organization.contract.ScopedAuthorityQuery;
import com.skillproof.backend.quiz.contract.QuestionMediaPolicy;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class QuestionRevisionService implements QuestionMediaPolicy {
  private final JdbcTemplate db;
  private final ScopedAuthorityQuery rights;
  private final IdentityAccessQuery users;
  private final QuizAuthoringService author;

  public QuestionRevisionService(
      JdbcTemplate d, ScopedAuthorityQuery r, IdentityAccessQuery u, QuizAuthoringService a) {
    db = d;
    rights = r;
    users = u;
    author = a;
  }

  private Map<String, Object> context(UUID revision) {
    return db.queryForMap(
        "select v.*,q.bank_id,b.organization_id,b.created_by bank_creator,b.title"
            + " bank_title,b.created_at bank_created_at,q.created_at question_created_at,q.archived"
            + " question_archived,b.archived bank_archived from question_version v join question q"
            + " on q.id=v.question_id join question_bank b on b.id=q.bank_id where v.id=?",
        revision);
  }

  private void require(UUID actor, Map<String, Object> c, String action) {
    allow(Boolean.TRUE.equals(db.queryForObject("""
        SELECT coalesce(d.created_by, b.created_by) = ?
        FROM question q JOIN question_bank b ON b.id = q.bank_id
        JOIN question_version v ON v.question_id = q.id AND v.version_no = 1
        LEFT JOIN question_revision_detail d ON d.revision_id = v.id
        WHERE q.id = ?
        """, Boolean.class, actor, c.get("question_id"))));
    if (c.get("organization_id") == null)
      allow(users.isActiveLearner(actor) && actor.equals(c.get("bank_creator")));
    else rights.require(actor, id(c, "organization_id"), action, "BANK", id(c, "bank_id"));
  }

  public void write(UUID actor, UUID revision) {
    var c = context(revision);
    require(actor, c, "QUESTION_EDIT");
    check(
        !Boolean.TRUE.equals(c.get("question_archived"))
            && !Boolean.TRUE.equals(c.get("bank_archived")),
        "QUESTION_ARCHIVED");
    check(
        db.queryForObject(
                "select count(*) from question_revision_detail where revision_id=? and"
                    + " state='DRAFT'",
                Integer.class,
                revision)
            == 1,
        "REVISION_IMMUTABLE");
  }

  public void read(UUID actor, UUID revision) {
    require(actor, context(revision), "BANK_VIEW");
  }

  public void readAsset(UUID actor, UUID revision, UUID media) {
    var c = context(revision);
    boolean author =
        c.get("organization_id") == null
            ? users.isActiveLearner(actor) && actor.equals(c.get("bank_creator"))
            : rights.allowed(
                actor, id(c, "organization_id"), "BANK_VIEW", "BANK", id(c, "bank_id"));
    var links =
        db.queryForList(
            "select purpose from question_attachment where media_id=? and revision_id=?",
            media,
            revision);
    if (links.isEmpty()) {
      allow(
          users.isActiveLearner(actor)
              && db.queryForObject(
                      "select count(*) from media_asset where id=? and owner_user_id=?",
                      Integer.class,
                      media,
                      actor)
                  == 1);
      return;
    }
    boolean secret = links.stream().anyMatch(x -> "EXPLANATION".equals(x.get("purpose")));
    if (author) {
      if (secret && c.get("organization_id") != null)
        rights.require(
            actor, id(c, "organization_id"), "QUESTION_KEY_VIEW", "BANK", id(c, "bank_id"));
      return;
    }
    allow(users.isActiveLearner(actor) && !links.isEmpty() && !secret);
    int community =
        db.queryForObject(
            "select count(*) from community_attempt a join community_question q on"
                + " q.revision_id=a.revision_id where a.learner_id=? and q.question_version_id=?",
            Integer.class,
            actor,
            revision);
    int official =
        db.queryForObject(
            "select count(*) from assessment_attempt a join attempt_question q on q.attempt_id=a.id"
                + " where a.learner_id=? and q.question_version_id=?",
            Integer.class,
            actor,
            revision);
    int battle =
        db.queryForObject(
            "select count(*) from battle_participant p join battle_question q on"
                + " q.battle_id=p.battle_id join battle_session s on s.id=p.battle_id where"
                + " p.learner_id=? and q.question_version_id=? and s.starts_at is not null and"
                + " s.starts_at+((q.position-1)*s.question_seconds)*interval '1 second'<=now()",
            Integer.class,
            actor,
            revision);
    allow(community + official + battle > 0);
  }

  public record Metadata(
      UUID skillId,
      int difficulty,
      String explanation,
      Integer minSeconds,
      Integer maxSeconds,
      boolean battleEnabled,
      boolean communityEnabled) {}

  @Transactional
  public UUID draft(
      UUID actor,
      UUID bank,
      UUID question,
      UUID baseRevision,
      String stem,
      List<QuizAuthoringService.Option> options,
      Metadata meta) {
    if (question != null) {
      db.queryForMap("select id from question where id=? for update", question);
      var active =
          db.queryForList(
              "select revision_id from question_active_revision where question_id=?", question);
      UUID current = active.isEmpty() ? null : id(active.getFirst(), "revision_id");
      check(Objects.equals(current, baseRevision), "QUESTION_BASE_CONFLICT");
    }
    var result =
        question == null
            ? author.addQuestion(actor, bank, stem, options)
            : author.revise(actor, question, stem, options, baseRevision);
    @SuppressWarnings("unchecked")
    var v = (Map<String, Object>) result.get("version");
    UUID revision = (UUID) v.get("id");
    db.update(
        "insert into question_revision_detail(revision_id,state,created_by,base_revision_id)"
            + " values(?,'DRAFT',?,?) on conflict(revision_id) do nothing",
        revision,
        actor,
        baseRevision);
    update(actor, revision, 0, meta);
    return revision;
  }

  @Transactional
  public void update(UUID actor, UUID revision, long expected, Metadata m) {
    check(m != null && expected >= 0, "METADATA_REQUIRED");
    write(actor, revision);
    if (m.battleEnabled()) {
      var c = context(revision);
      check(c.get("organization_id") != null, "OFFICIAL_BATTLE_POOL_REQUIRED");
      rights.require(
          actor, id(c, "organization_id"), "BATTLE_POOL_MANAGE", "BANK", id(c, "bank_id"));
    }
    check(m.difficulty() >= 1 && m.difficulty() <= 5, "DIFFICULTY");
    check(
        (m.minSeconds() == null || m.minSeconds() > 0)
            && (m.maxSeconds() == null || m.maxSeconds() > 0)
            && (m.minSeconds() == null
                || m.maxSeconds() == null
                || m.minSeconds() <= m.maxSeconds()),
        "TIMING_INVALID");
    check(m.explanation() != null && m.explanation().length() <= 10000, "EXPLANATION_INVALID");
    check(
        db.update(
                "update question_revision_detail set"
                    + " skill_id=?,difficulty=?,explanation=?,min_seconds=?,max_seconds=?,battle_enabled=?,community_enabled=?,updated_by=?,updated_at=now(),lock_version=lock_version+1"
                    + " where revision_id=? and state='DRAFT' and lock_version=?",
                m.skillId(),
                m.difficulty(),
                m.explanation(),
                m.minSeconds(),
                m.maxSeconds(),
                m.battleEnabled(),
                m.communityEnabled(),
                actor,
                revision,
                expected)
            == 1,
        "REVISION_CONFLICT");
  }

  @Transactional
  public void release(UUID actor, UUID revision, long expected) {
    var c = context(revision);
    db.queryForMap("select id from question where id=? for update", c.get("question_id"));
    write(actor, revision);
    var m =
        db.queryForMap(
            "select * from question_revision_detail where revision_id=? for update", revision);
    var active =
        db.queryForList(
            "select revision_id from question_active_revision where question_id=?",
            c.get("question_id"));
    check(
        Objects.equals(
            active.isEmpty() ? null : active.getFirst().get("revision_id"),
            m.get("base_revision_id")),
        "QUESTION_BASE_CONFLICT");
    check(m.get("skill_id") != null, "SKILL_REQUIRED");
    check(
        db.queryForObject(
                "select count(*) from question_option where question_version_id=? and correct",
                Integer.class,
                revision)
            == 1,
        "ANSWER_REQUIRED");
    check(
        db.update(
                "update question_revision_detail set"
                    + " state='RELEASED',released_at=now(),released_by=?,lock_version=lock_version+1"
                    + " where revision_id=? and lock_version=?",
                actor,
                revision,
                expected)
            == 1,
        "REVISION_CONFLICT");
    db.update(
        "insert into question_active_revision values(?,?) on conflict(question_id) do update set"
            + " revision_id=excluded.revision_id",
        c.get("question_id"),
        revision);
  }

  @Transactional
  public void attach(
      UUID actor, UUID revision, UUID media, UUID option, String purpose, String alt) {
    db.queryForMap(
        "select revision_id from question_revision_detail where revision_id=? for update",
        revision);
    write(actor, revision);
    check(Set.of("PROMPT", "OPTION", "EXPLANATION").contains(purpose), "ATTACHMENT_PURPOSE");
    check(alt != null && alt.length() <= 1000, "ALT_TEXT");
    if (option != null)
      check(
          db.queryForObject(
                  "select count(*) from media_asset where id=? and mime_type like 'image/%'",
                  Integer.class, media)
              == 1,
          "OPTION_IMAGE_ONLY");
    db.update(
        "insert into question_attachment values(?,?,?,?,?,?)",
        UUID.randomUUID(),
        revision,
        media,
        option,
        purpose,
        alt);
  }

  @Transactional
  public void detach(UUID actor, UUID revision, UUID attachment) {
    db.queryForMap(
        "select revision_id from question_revision_detail where revision_id=? for update",
        revision);
    write(actor, revision);
    db.update("delete from question_attachment where id=? and revision_id=?", attachment, revision);
  }

  public Map<String, Object> detail(UUID actor, UUID revision) {
    var c = context(revision);
    read(actor, revision);
    boolean key =
        c.get("organization_id") == null
            || rights.allowed(
                actor, id(c, "organization_id"), "QUESTION_KEY_VIEW", "BANK", id(c, "bank_id"));
    var meta =
        db.queryForList("select * from question_revision_detail where revision_id=?", revision);
    if (!key) meta.forEach(m -> m.remove("explanation"));
    var opts =
        db.queryForList(
            "select id,position,body"
                + (key ? ",correct" : "")
                + " from question_option where question_version_id=? order by position",
            revision);
    return Map.of(
        "question",
        c,
        "metadata",
        meta,
        "options",
        opts,
        "attachments",
        db.queryForList(
            "select * from question_attachment where revision_id=?"
                + (key ? "" : " and purpose<>'EXPLANATION'"),
            revision),
        "usage",
        db.queryForList(
            "select assessment_id from assessment_question where question_version_id=?", revision));
  }
}

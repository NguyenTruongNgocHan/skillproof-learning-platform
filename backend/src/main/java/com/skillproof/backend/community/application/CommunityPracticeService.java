package com.skillproof.backend.community.application;

import static com.skillproof.backend.common.feature.FeatureSupport.*;

import com.skillproof.backend.access.contract.AccessEntitlementQuery;
import com.skillproof.backend.commerce.contract.ProductOfferQuery.Offer;
import com.skillproof.backend.commerce.domain.ProductType;
import com.skillproof.backend.community.contract.CommunityOfferQuery;
import com.skillproof.backend.identity.contract.IdentityAccessQuery;
import com.skillproof.backend.organization.contract.ScopedAuthorityQuery;
import java.time.*;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CommunityPracticeService implements CommunityOfferQuery {
  @org.springframework.beans.factory.annotation.Autowired
  private com.skillproof.backend.operations.contract.ActivityJournal journal;

  private final JdbcTemplate db;
  private final IdentityAccessQuery users;
  private final ScopedAuthorityQuery rights;
  private final org.springframework.beans.factory.ObjectProvider<AccessEntitlementQuery> access;

  public CommunityPracticeService(
      JdbcTemplate d,
      IdentityAccessQuery u,
      ScopedAuthorityQuery r,
      org.springframework.beans.factory.ObjectProvider<AccessEntitlementQuery> a) {
    db = d;
    users = u;
    rights = r;
    access = a;
  }

  public record Draft(
      UUID contentId,
      String kind,
      String title,
      String description,
      UUID skillId,
      int difficulty,
      int durationSeconds,
      long priceVnd,
      String license,
      List<UUID> questions) {}

  @Transactional
  public UUID draft(UUID actor, Draft d) {
    allow(users.isActiveLearner(actor));
    check(d.kind() == null || Set.of("QUIZ", "MOCK").contains(d.kind()), "PRACTICE_KIND");
    check(
        d.questions() != null
            && !d.questions().isEmpty()
            && d.questions().size() <= 100
            && new HashSet<>(d.questions()).size() == d.questions().size(),
        "QUESTIONS_INVALID");
    check(
        d.difficulty() >= 1
            && d.difficulty() <= 5
            && d.durationSeconds() >= 60
            && d.durationSeconds() <= 14400,
        "PRACTICE_RULES");
    UUID content = d.contentId();
    if (content == null) {
      content = UUID.randomUUID();
      db.update(
          "insert into community_content(id,creator_id,title,status) values(?,?,?,'DRAFT')",
          content,
          actor,
          text(d.title(), 180));
      db.update(
          "update community_content set kind=? where id=?",
          d.kind() == null ? "QUIZ" : d.kind(),
          content);
    } else {
      var c = db.queryForMap("select * from community_content where id=? for update", content);
      allow(actor.equals(c.get("creator_id")));
      check(!"REMOVED".equals(c.get("status")), "CONTENT_REMOVED");
    }
    int n =
        db.queryForObject(
            "select coalesce(max(revision_no),0)+1 from community_revision where content_id=?",
            Integer.class,
            content);
    UUID revision = UUID.randomUUID();
    db.update(
        "insert into community_revision values(?,?,?,?,?,?,?,?,?,null)",
        revision,
        content,
        n,
        text(d.description(), 4000),
        d.skillId(),
        d.difficulty(),
        d.durationSeconds(),
        d.priceVnd(),
        text(d.license(), 200));
    int pos = 0;
    Set<UUID> roots = new HashSet<>();
    for (UUID q : d.questions()) {
      var source =
          db.queryForMap(
              "select q.question_id,b.organization_id,b.id"
                  + " bank_id,b.created_by,r.state,r.community_enabled from question_version q join"
                  + " question x on x.id=q.question_id join question_bank b on b.id=x.bank_id left"
                  + " join question_revision_detail r on r.revision_id=q.id where q.id=? and not"
                  + " x.archived and not b.archived",
              q);
      check(!"DRAFT".equals(source.get("state")), "QUESTION_NOT_RELEASED");
      check(roots.add(id(source, "question_id")), "DUPLICATE_QUESTION_ROOT");
      if (source.get("organization_id") == null) allow(actor.equals(source.get("created_by")));
      else {
        check(Boolean.TRUE.equals(source.get("community_enabled")), "COMMUNITY_REUSE_NOT_ALLOWED");
        rights.require(
            actor, id(source, "organization_id"), "QUESTION_REUSE", "BANK", id(source, "bank_id"));
      }
      db.update("insert into community_question values(?,?,?)", revision, q, ++pos);
    }
    return revision;
  }

  @Transactional
  public void publish(UUID actor, UUID revision) {
    var r =
        db.queryForMap(
            "select r.*,c.creator_id,c.status from community_revision r join community_content c on"
                + " c.id=r.content_id where r.id=? for update of c,r",
            revision);
    allow(users.isActiveLearner(actor) && actor.equals(r.get("creator_id")));
    check(!"REMOVED".equals(r.get("status")), "CONTENT_REMOVED");
    check(
        db.queryForObject(
                "select count(*) from community_question where revision_id=?",
                Integer.class,
                revision)
            > 0,
        "EMPTY_PRACTICE");
    // Revalidate at publication: draft creation does not reserve reuse rights.
    for (var source :
        db.queryForList(
            "select q.question_id,b.organization_id,b.id"
                + " bank_id,b.created_by,r.state,r.community_enabled,x.archived"
                + " question_archived,b.archived bank_archived from community_question cq join"
                + " question_version q on q.id=cq.question_version_id join question x on"
                + " x.id=q.question_id join question_bank b on b.id=x.bank_id left join"
                + " question_revision_detail r on r.revision_id=q.id where cq.revision_id=?",
            revision)) {
      check(
          !Boolean.TRUE.equals(source.get("question_archived"))
              && !Boolean.TRUE.equals(source.get("bank_archived")),
          "QUESTION_ARCHIVED");
      check(!"DRAFT".equals(source.get("state")), "QUESTION_NOT_RELEASED");
      if (source.get("organization_id") == null) allow(actor.equals(source.get("created_by")));
      else {
        check(Boolean.TRUE.equals(source.get("community_enabled")), "COMMUNITY_REUSE_NOT_ALLOWED");
        rights.require(
            actor, id(source, "organization_id"), "QUESTION_REUSE", "BANK", id(source, "bank_id"));
      }
    }
    db.update(
        "update community_revision set published_at=now() where id=? and published_at is null",
        revision);
    db.update("update community_content set status='PUBLISHED' where id=?", r.get("content_id"));
  }

  public Offer offer(UUID revision) {
    var r =
        db.queryForMap(
            "select r.*,c.title,c.status from community_revision r join community_content c on"
                + " c.id=r.content_id where r.id=?",
            revision);
    boolean available = "PUBLISHED".equals(r.get("status")) && r.get("published_at") != null;
    return new Offer(
        ProductType.COMMUNITY,
        revision,
        null,
        (String) r.get("title"),
        ((Number) r.get("price_vnd")).longValue(),
        available,
        available);
  }

  public List<Map<String, Object>> discover(int page) {
    return db.queryForList(
        "select c.id,c.title,r.id revision_id,r.description,r.skill_id,r.difficulty,r.price_vnd"
            + " from community_content c join lateral(select * from community_revision x where"
            + " x.content_id=c.id and x.published_at is not null order by revision_no desc limit 1)"
            + " r on true where c.status='PUBLISHED' order by c.created_at desc limit 20 offset ?",
        Math.max(0, page) * 20);
  }

  @Transactional
  public UUID start(UUID actor, UUID revision) {
    allow(users.isActiveLearner(actor));
    users.lockActiveAccount(actor);
    access.getObject().require(actor, ProductType.COMMUNITY, revision);
    var existing =
        db.queryForList(
            "select id,deadline_at from community_attempt where learner_id=? and revision_id=? and"
                + " finished_at is null",
            actor,
            revision);
    if (!existing.isEmpty()) return id(existing.getFirst(), "id");
    int duration =
        db.queryForObject(
            "select duration_seconds from community_revision where id=?", Integer.class, revision);
    UUID id = UUID.randomUUID();
    db.update(
        "insert into community_attempt(id,revision_id,learner_id,started_at,deadline_at)"
            + " values(?,?,?,now(),now()+(? * interval '1 second'))",
        id,
        revision,
        actor,
        duration);
    return id;
  }

  public Map<String, Object> attempt(UUID actor, UUID attempt) {
    var a = db.queryForMap("select * from community_attempt where id=?", attempt);
    allow(users.isActiveLearner(actor) && actor.equals(a.get("learner_id")));
    var questions =
        db.queryForList(
            "select v.id,v.stem,q.position from community_question q join question_version v on"
                + " v.id=q.question_version_id where q.revision_id=? order by q.position",
            a.get("revision_id"));
    for (var q : questions)
      q.put(
          "options",
          db.queryForList(
              "select id,body,position from question_option where question_version_id=? order by"
                  + " position",
              q.get("id")));
    return Map.of("attempt", a, "questions", questions);
  }

  @Transactional
  public void answer(UUID actor, UUID attempt, UUID question, UUID option) {
    var a =
        db.queryForMap(
            "select *,deadline_at>now() timely from community_attempt where id=? for update",
            attempt);
    allow(users.isActiveLearner(actor) && actor.equals(a.get("learner_id")));
    check(a.get("finished_at") == null && Boolean.TRUE.equals(a.get("timely")), "ATTEMPT_CLOSED");
    check(
        db.queryForObject(
                "select count(*) from community_question q join question_option o on"
                    + " o.question_version_id=q.question_version_id where q.revision_id=? and"
                    + " q.question_version_id=? and o.id=?",
                Integer.class,
                a.get("revision_id"),
                question,
                option)
            == 1,
        "OPTION_CONTEXT");
    db.update(
        "insert into community_answer values(?,?,?) on conflict(attempt_id,question_version_id) do"
            + " update set selected_option_id=excluded.selected_option_id",
        attempt,
        question,
        option);
  }

  @Transactional
  public Map<String, Object> finish(UUID actor, UUID attempt) {
    var a = db.queryForMap("select * from community_attempt where id=? for update", attempt);
    allow(users.isActiveLearner(actor) && actor.equals(a.get("learner_id")));
    if (a.get("finished_at") == null) {
      int total =
          db.queryForObject(
              "select count(*) from community_question where revision_id=?",
              Integer.class,
              a.get("revision_id"));
      int correct =
          db.queryForObject(
              "select count(*) from community_answer x join question_option o on"
                  + " o.id=x.selected_option_id where x.attempt_id=? and o.correct",
              Integer.class,
              attempt);
      db.update(
          "update community_attempt set finished_at=now(),score_percent=? where id=?",
          total == 0 ? 0 : 100 * correct / total,
          attempt);
    }
    return db.queryForMap("select * from community_attempt where id=?", attempt);
  }

  @Transactional
  public void rate(UUID actor, UUID content, int rating) {
    allow(users.isActiveLearner(actor));
    check(rating >= 1 && rating <= 5, "RATING");
    var c = db.queryForMap("select * from community_content where id=?", content);
    check(!actor.equals(c.get("creator_id")), "SELF_RATING");
    check(
        db.queryForObject(
                "select count(*) from community_attempt a join community_revision r on"
                    + " r.id=a.revision_id where r.content_id=? and a.learner_id=? and"
                    + " a.finished_at is not null",
                Integer.class,
                content,
                actor)
            > 0,
        "EXPERIENCE_REQUIRED");
    db.update(
        "insert into community_rating values(?,?,?,now()) on conflict(content_id,learner_id) do"
            + " update set rating=excluded.rating,updated_at=now()",
        content,
        actor,
        rating);
  }

  @Transactional
  public void visibility(UUID actor, UUID content, String status, String reason) {
    var c = db.queryForMap("select * from community_content where id=? for update", content);
    if ("REMOVED".equals(status)) {
      allow(users.isActiveAdmin(actor));
      text(reason, 2000);
    } else {
      allow(users.isActiveLearner(actor) && actor.equals(c.get("creator_id")));
      check(
          Set.of("DRAFT", "PUBLISHED", "UNPUBLISHED").contains(status)
              && !"REMOVED".equals(c.get("status")),
          "CONTENT_STATE");
      check(!"PUBLISHED".equals(status), "USE_PUBLISH_COMMAND");
    }
    db.update("update community_content set status=? where id=?", status, content);
    journal.record(actor, null, "COMMUNITY_" + status, content, reason == null ? "" : reason);
  }
}

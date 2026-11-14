package com.skillproof.backend.realtime.application;

import com.skillproof.backend.realtime.contract.RealtimeTransport;
import com.skillproof.backend.motivation.MotivationService;
import static com.skillproof.backend.common.feature.FeatureSupport.*;

import com.skillproof.backend.identity.contract.*;
import com.skillproof.backend.realtime.domain.BattleRules;
import java.time.*;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class BattleService {
  private final MotivationService motivation;
  private final JdbcTemplate db;
  private final StringRedisTemplate redis;
  private final SessionAccessQuery sessions;
  private final int count, seconds, grace, k;

  public BattleService(
      JdbcTemplate d,
      StringRedisTemplate r,
      SessionAccessQuery s,
      MotivationService motivation,
      @Value("${skillproof.realtime.question-count:5}") int n,
      @Value("${skillproof.realtime.question-seconds:20}") int sec,
      @Value("${skillproof.realtime.reconnect-seconds:30}") int grace,
      @Value("${skillproof.realtime.elo-k-factor:32}") int k) {
    db = d;
    redis = r;
    sessions = s;
    this.motivation = motivation;
    count = n;
    seconds = sec;
    this.grace = grace;
    this.k = k;
    if (n < 1 || n > 50 || sec < 5 || sec > 300 || grace < 5 || k < 1 || k > 100)
      throw new IllegalArgumentException("Battle rules outside bounds");
  }

  public record Connection(UUID actor, UUID session) {}

  public String ticket(UUID actor, UUID session) {
    allow(sessions.active(actor, session));
    String token = token();
    redis
        .opsForValue()
        .set("sp:ws:ticket:" + hash(token), actor + ":" + session, RealtimeTransport.TICKET_TTL);
    return token;
  }

  public Connection consume(String token) {
    String value = redis.opsForValue().getAndDelete("sp:ws:ticket:" + hash(text(token, 200)));
    check(value != null, "WS_AUTH_INVALID");
    String[] parts = value.split(":");
    var c = new Connection(UUID.fromString(parts[0]), UUID.fromString(parts[1]));
    allow(sessions.active(c.actor(), c.session()));
    return c;
  }

  public void live(Connection c, String socket) {
    allow(sessions.active(c.actor(), c.session()));
    redis.opsForValue().set("sp:ws:connection:" + c.actor(), socket, Duration.ofSeconds(45));
  }

  public void authorize(Connection c, String socket) {
    check(c != null, "WS_AUTH_INVALID");
    String rate = "sp:ws:rate:" + c.actor() + ":" + (System.currentTimeMillis() / 1000);
    Long requests = redis.opsForValue().increment(rate);
    if (requests != null && requests == 1) redis.expire(rate, Duration.ofSeconds(2));
    check(requests != null && requests <= 40, "WS_RATE_LIMIT");
    allow(
        sessions.active(c.actor(), c.session())
            && socket.equals(redis.opsForValue().get("sp:ws:connection:" + c.actor())));
    live(c, socket);
  }

  @Transactional
  public void disconnected(Connection c, String socket) {
    coordination();
    var script =
        new org.springframework.data.redis.core.script.DefaultRedisScript<Long>(
            "if redis.call('get',KEYS[1])==ARGV[1] then return redis.call('del',KEYS[1]) else"
                + " return 0 end",
            Long.class);
    Long removed = redis.execute(script, List.of("sp:ws:connection:" + c.actor()), socket);
    if (Long.valueOf(1).equals(removed))
      db.update(
          "delete from battle_reservation where learner_id=? and battle_id is null", c.actor());
  }

  private void coordination() {
    db.queryForObject("select pg_advisory_xact_lock(924017)", Object.class);
  }

  @Transactional
  public Map<String, Object> join(UUID actor, UUID skill) {
    coordination();
    check(
        db.queryForObject("select count(*) from skill where id=? and active", Integer.class, skill)
            == 1,
        "SKILL_UNAVAILABLE");
    var existing = db.queryForList("select * from battle_reservation where learner_id=?", actor);
    if (!existing.isEmpty()) {
      check(skill.equals(existing.getFirst().get("skill_id")), "QUEUE_CONTEXT_CONFLICT");
      return existing.getFirst();
    }
    check(
        db.queryForObject(
                """
                SELECT count(*) FROM question_contribution c
                JOIN question_active_revision a ON a.revision_id = c.approved_revision_id
                JOIN question q ON q.id = a.question_id AND NOT q.archived
                WHERE c.status = 'APPROVED' AND c.battle_allowed AND c.skill_id = ?
                  AND (c.source_revision_id IS NULL OR EXISTS (
                    SELECT 1 FROM question_version source
                    JOIN question original ON original.id = source.question_id AND NOT original.archived
                    JOIN question_bank workspace ON workspace.id = original.bank_id AND NOT workspace.archived
                    JOIN organization issuer ON issuer.id = workspace.organization_id
                        AND issuer.status = 'APPROVED'
                    WHERE source.id = c.source_revision_id
                  ))
                """,
                Integer.class,
                skill)
            >= count,
        "BATTLE_POOL_INSUFFICIENT");
    db.update("insert into battle_reservation(learner_id,skill_id) values(?,?)", actor, skill);
    redis.opsForZSet().add("sp:queue:" + skill, actor.toString(), System.currentTimeMillis());
    match(skill);
    return db.queryForMap("select * from battle_reservation where learner_id=?", actor);
  }

  @Transactional
  public void leave(UUID actor) {
    coordination();
    var r =
        db.queryForList("select * from battle_reservation where learner_id=? for update", actor);
    if (r.isEmpty()) return;
    check(r.getFirst().get("battle_id") == null, "MATCH_ALREADY_COMMITTED");
    db.update("delete from battle_reservation where learner_id=?", actor);
    redis.opsForZSet().remove("sp:queue:" + r.getFirst().get("skill_id"), actor.toString());
  }

  private int rating(UUID actor, UUID skill, String season) {
    db.update(
        "insert into battle_rating(learner_id,skill_id,season) values(?,?,?) on conflict do"
            + " nothing",
        actor,
        skill,
        season);
    return db.queryForObject(
        "select rating from battle_rating where learner_id=? and skill_id=? and season=?",
        Integer.class,
        actor,
        skill,
        season);
  }

  private void purgeOfflineWaiting(UUID skill) {
    // Keyset pagination: stale users beyond the first page must never hide live candidates.
    UUID after = new UUID(0, 0);
    while (true) {
      var page =
          db.queryForList(
              "select learner_id from battle_reservation where skill_id=? and battle_id is null and"
                  + " learner_id>? and queued_at<now()-interval '45 seconds' order by learner_id"
                  + " limit 200",
              skill,
              after);
      if (page.isEmpty()) return;
      for (var row : page) {
        UUID learner = id(row, "learner_id");
        if (!Boolean.TRUE.equals(redis.hasKey("sp:ws:connection:" + learner)))
          db.update(
              "delete from battle_reservation where learner_id=? and battle_id is null", learner);
        after = learner;
      }
    }
  }

  private void match(UUID skill) {
    purgeOfflineWaiting(skill);
    String season = BattleRules.season(Instant.now());
    var waiting =
        db.queryForList(
            "select * from battle_reservation where skill_id=? and battle_id is null order by"
                + " queued_at,learner_id limit 100 for update",
            skill);
    waiting =
        waiting.stream()
            .filter(
                row ->
                    Boolean.TRUE.equals(redis.hasKey("sp:ws:connection:" + row.get("learner_id"))))
            .toList();
    if (waiting.size() < 2) return;
    for (int firstIndex = 0; firstIndex < waiting.size() - 1; firstIndex++) {
      var first = waiting.get(firstIndex);
      UUID a = id(first, "learner_id");
      int ra = rating(a, skill, season);
      long waited =
          Duration.between(((java.sql.Timestamp) first.get("queued_at")).toInstant(), Instant.now())
              .getSeconds();
      int window = (int) Math.min(800, 100 + waited * 5);
      for (int i = firstIndex + 1; i < waiting.size(); i++) {
        UUID b = id(waiting.get(i), "learner_id");
        int rb = rating(b, skill, season);
        if (Math.abs(ra - rb) > window) continue;
        var pool =
            db.queryForList(
                """
                SELECT c.approved_revision_id AS id FROM question_contribution c
                JOIN question_active_revision a ON a.revision_id = c.approved_revision_id
                JOIN question q ON q.id = a.question_id AND NOT q.archived
                WHERE c.status = 'APPROVED' AND c.battle_allowed AND c.skill_id = ?
                  AND (c.source_revision_id IS NULL OR EXISTS (
                    SELECT 1 FROM question_version source
                    JOIN question original ON original.id = source.question_id AND NOT original.archived
                    JOIN question_bank workspace ON workspace.id = original.bank_id AND NOT workspace.archived
                    JOIN organization issuer ON issuer.id = workspace.organization_id
                        AND issuer.status = 'APPROVED'
                    WHERE source.id = c.source_revision_id
                  ))
                ORDER BY random() LIMIT ?
                """,
                skill,
                count);
        if (pool.size() < count) return;
        UUID battle = UUID.randomUUID();
        db.update(
            "insert into"
                + " battle_session(id,skill_id,season,status,question_seconds,question_count,ruleset)"
                + " values(?,?,?,'MATCHED',?,?,?)",
            battle,
            skill,
            season,
            seconds,
            count,
            "correct100-v1:elo-k" + k + ":grace" + grace);
        db.update(
            "insert into battle_participant(battle_id,learner_id,initial_rating)"
                + " values(?,?,?),(?,?,?)",
            battle,
            a,
            ra,
            battle,
            b,
            rb);
        int pos = 0;
        for (var q : pool)
          db.update("insert into battle_question values(?,?,?)", battle, ++pos, q.get("id"));
        db.update(
            "update battle_reservation set battle_id=? where learner_id in(?,?)", battle, a, b);
        redis.opsForZSet().remove("sp:queue:" + skill, a.toString(), b.toString());
        redis.opsForValue().set("sp:battle:" + battle, "MATCHED", Duration.ofHours(2));
        return;
      }
    }
  }

  private Map<String, Object> lock(UUID battle) {
    return db.queryForMap("select * from battle_session where id=? for update", battle);
  }

  private void participant(UUID actor, UUID battle) {
    check(
        db.queryForObject(
                "select count(*) from battle_participant where battle_id=? and learner_id=?",
                Integer.class,
                battle,
                actor)
            == 1,
        "WS_NOT_PARTICIPANT");
  }

  @Transactional
  public void ready(UUID actor, UUID battle) {
    var b = lock(battle);
    participant(actor, battle);
    check(Set.of("MATCHED", "COUNTDOWN").contains(b.get("status")), "BATTLE_INVALID_STATE");
    if ("COUNTDOWN".equals(b.get("status"))) return;
    db.update(
        "update battle_participant set ready=true where battle_id=? and learner_id=?",
        battle,
        actor);
    if (db.queryForObject(
            "select count(*) from battle_participant where battle_id=? and ready",
            Integer.class,
            battle)
        == 2) {
      db.update(
          "update battle_session set status='COUNTDOWN',starts_at=now()+interval '3"
              + " seconds',sequence=sequence+1 where id=?",
          battle);
      redis.opsForValue().set("sp:battle:" + battle, "COUNTDOWN", Duration.ofHours(2));
    }
  }

  @Transactional
  public Map<String, Object> answer(
      UUID actor, UUID battle, int position, UUID option, UUID submission) {
    var b = lock(battle);
    participant(actor, battle);
    var duplicate =
        db.queryForList(
            "select * from battle_answer where learner_id=? and submission_id=?",
            actor,
            submission);
    if (!duplicate.isEmpty()) {
      var old = duplicate.getFirst();
      check(
          battle.equals(old.get("battle_id"))
              && position == ((Number) old.get("position")).intValue()
              && option.equals(old.get("option_id")),
          "SUBMISSION_ID_REUSED");
      return Map.of(
          "submissionId",
          submission,
          "accepted",
          true,
          "battleId",
          battle,
          "sequence",
          db.queryForObject("select sequence from battle_session where id=?", Long.class, battle));
    }
    advance(b);
    b = lock(battle);
    check("RUNNING".equals(b.get("status")), "BATTLE_INVALID_STATE");
    Instant start = ((java.sql.Timestamp) b.get("starts_at")).toInstant();
    int round =
        BattleRules.round(start, Instant.now(), ((Number) b.get("question_seconds")).intValue());
    check(
        round == position && round <= ((Number) b.get("question_count")).intValue(),
        "QUESTION_WINDOW_CLOSED");
    var q =
        db.queryForMap(
            "select x.question_version_id,o.correct from battle_question x join question_option o"
                + " on o.question_version_id=x.question_version_id where x.battle_id=? and"
                + " x.position=? and o.id=?",
            battle,
            position,
            option);
    check(
        db.queryForObject(
                "select count(*) from battle_answer where battle_id=? and learner_id=? and"
                    + " position=?",
                Integer.class,
                battle,
                actor,
                position)
            == 0,
        "ANSWER_ALREADY_ACCEPTED");
    boolean correct = Boolean.TRUE.equals(q.get("correct"));
    db.update(
        "insert into"
            + " battle_answer(battle_id,learner_id,position,submission_id,question_version_id,option_id,correct,points)"
            + " values(?,?,?,?,?,?,?,?)",
        battle,
        actor,
        position,
        submission,
        q.get("question_version_id"),
        option,
        correct,
        correct ? 100 : 0);
    db.update("update battle_session set sequence=sequence+1 where id=?", battle);
    return Map.of(
        "submissionId",
        submission,
        "accepted",
        true,
        "battleId",
        battle,
        "sequence",
        db.queryForObject("select sequence from battle_session where id=?", Long.class, battle));
  }

  private void advance(Map<String, Object> b) {
    UUID battle = id(b, "id");
    String status = (String) b.get("status");
    if ("FINISHED".equals(status)) return;
    Instant now = Instant.now();
    if (b.get("starts_at") != null
        && !now.isBefore(((java.sql.Timestamp) b.get("starts_at")).toInstant())
        && Duration.between(((java.sql.Timestamp) b.get("last_tick_at")).toInstant(), now)
                .getSeconds()
            > Integer.parseInt(((String) b.get("ruleset")).split(":grace")[1])) {
      finish(b, "VOID", null, "SERVER_RECOVERY_WINDOW_EXCEEDED");
      return;
    }
    db.update("update battle_session set last_tick_at=now() where id=?", battle);
    if ("MATCHED".equals(status)
        && Duration.between(((java.sql.Timestamp) b.get("created_at")).toInstant(), now)
                .getSeconds()
            > 60) {
      finish(b, "VOID", null, "READY_TIMEOUT");
      return;
    }
    if (b.get("starts_at") == null) return;
    Instant start = ((java.sql.Timestamp) b.get("starts_at")).toInstant();
    if (now.isBefore(start)) return;
    int round = BattleRules.round(start, now, ((Number) b.get("question_seconds")).intValue());
    if (round > ((Number) b.get("question_count")).intValue()) {
      finish(b, "VALID", null, "QUESTIONS_FINISHED");
      return;
    }
    db.update(
        "update battle_session set status='RUNNING',round_no=?,sequence=sequence+1 where id=? and"
            + " (status<>'RUNNING' or round_no<>?)",
        round,
        battle,
        round);
    var ps = db.queryForList("select * from battle_participant where battle_id=?", battle);
    List<UUID> overdue = new ArrayList<>();
    for (var p : ps) {
      UUID learner = id(p, "learner_id");
      boolean online = Boolean.TRUE.equals(redis.hasKey("sp:ws:connection:" + learner));
      if (online) {
        db.update(
            "update battle_participant set disconnected_at=null where battle_id=? and learner_id=?",
            battle,
            learner);
      } else if (p.get("disconnected_at") == null) {
        db.update(
            "update battle_participant set disconnected_at=now() where battle_id=? and"
                + " learner_id=?",
            battle,
            learner);
      } else if (Duration.between(((java.sql.Timestamp) p.get("disconnected_at")).toInstant(), now)
              .getSeconds()
          >= Integer.parseInt(((String) b.get("ruleset")).split(":grace")[1])) overdue.add(learner);
    }
    if (overdue.size() == 2) finish(b, "VOID", null, "BOTH_DISCONNECTED");
    else if (overdue.size() == 1) {
      UUID winner =
          ps.stream()
              .map(p -> id(p, "learner_id"))
              .filter(x -> !x.equals(overdue.getFirst()))
              .findFirst()
              .orElseThrow();
      finish(b, "VALID", winner, "DISCONNECT_FORFEIT");
    }
  }

  private void finish(Map<String, Object> b, String status, UUID forcedWinner, String reason) {
    UUID battle = id(b, "id");
    if (db.queryForObject(
            "select count(*) from battle_result where battle_id=?", Integer.class, battle)
        > 0) return;
    var ps =
        db.queryForList(
            "select p.learner_id,coalesce(sum(a.points),0) score from battle_participant p left"
                + " join battle_answer a on a.battle_id=p.battle_id and a.learner_id=p.learner_id"
                + " where p.battle_id=? group by p.learner_id order by p.learner_id",
            battle);
    check(ps.size() == 2, "BATTLE_PARTICIPANT_COUNT");
    UUID a = id(ps.get(0), "learner_id"), c = id(ps.get(1), "learner_id");
    long sa = ((Number) ps.get(0).get("score")).longValue(),
        sc = ((Number) ps.get(1).get("score")).longValue();
    UUID winner =
        "VOID".equals(status)
            ? null
            : forcedWinner != null ? forcedWinner : sa == sc ? null : sa > sc ? a : c;
    db.update(
        "insert into battle_result(battle_id,status,winner_id,reason) values(?,?,?,?)",
        battle,
        status,
        winner,
        reason);
    if ("VALID".equals(status)) {
      UUID skill = id(b, "skill_id");
      String season = (String) b.get("season");
      rating(a, skill, season);
      rating(c, skill, season);
      var ratings =
          db.queryForList(
              "select * from battle_rating where learner_id in(?,?) and skill_id=? and season=?"
                  + " order by learner_id for update",
              a,
              c,
              skill,
              season);
      int ra = ((Number) ratings.get(0).get("rating")).intValue(),
          rc = ((Number) ratings.get(1).get("rating")).intValue();
      int matchK = Integer.parseInt(((String) b.get("ruleset")).split(":elo-k")[1].split(":")[0]);
      int delta =
          BattleRules.ratingDelta(ra, rc, winner == null ? 0.5 : winner.equals(a) ? 1 : 0, matchK);
      int change = Math.max(-ra, Math.min(rc, delta));
      applyRating(battle, a, skill, season, ra, ra + change);
      applyRating(battle, c, skill, season, rc, rc - change);
      boolean completed = !"DISCONNECT_FORFEIT".equals(reason);
      motivation.battleCompleted(battle, a, a.equals(winner), completed || a.equals(winner));
      motivation.battleCompleted(battle, c, c.equals(winner), completed || c.equals(winner));
    }
    db.update(
        "update battle_session set status='FINISHED',finished_at=now(),sequence=sequence+1 where"
            + " id=?",
        battle);
    db.update("delete from battle_reservation where battle_id=?", battle);
    org.springframework.transaction.support.TransactionSynchronizationManager
        .registerSynchronization(
            new org.springframework.transaction.support.TransactionSynchronization() {
              public void afterCommit() {
                try {
                  redis
                      .opsForValue()
                      .set("sp:battle:" + battle, "FINISHED", Duration.ofMinutes(30));
                } catch (RuntimeException ignored) {
                }
              }
            });
  }

  private void applyRating(UUID battle, UUID actor, UUID skill, String season, int old, int value) {
    db.update(
        "insert into battle_rating_history values(?,?,?,?,?,?)",
        battle,
        actor,
        skill,
        season,
        old,
        value);
    db.update(
        "update battle_rating set rating=?,battle_count=battle_count+1 where learner_id=? and"
            + " skill_id=? and season=?",
        value,
        actor,
        skill,
        season);
  }

  @Transactional
  public Map<String, Object> snapshot(UUID actor, UUID battle) {
    var b = lock(battle);
    participant(actor, battle);
    advance(b);
    b = lock(battle);
    var out = new LinkedHashMap<String, Object>();
    out.put("battle", b);
    out.put("serverTime", Instant.now());
    int round = ((Number) b.get("round_no")).intValue();
    boolean finished = "FINISHED".equals(b.get("status"));
    out.put(
        "participants",
        db.queryForList(
            "select p.learner_id,p.ready,p.disconnected_at,coalesce((select sum(a.points) from"
                + " battle_answer a where a.battle_id=p.battle_id and a.learner_id=p.learner_id and"
                + " (? or a.position<?)),0) score from battle_participant p where battle_id=?",
            finished,
            round,
            battle));
    if ("RUNNING".equals(b.get("status"))) {
      var q =
          db.queryForMap(
              "select x.position,v.id,v.stem from battle_question x join question_version v on"
                  + " v.id=x.question_version_id where x.battle_id=? and x.position=?",
              battle,
              round);
      q.put(
          "options",
          db.queryForList(
              "select id,body,position from question_option where question_version_id=? order by"
                  + " position",
              q.get("id")));
      q.put(
          "closesAt",
          ((java.sql.Timestamp) b.get("starts_at"))
              .toInstant()
              .plusSeconds((long) round * ((Number) b.get("question_seconds")).intValue()));
      out.put("question", q);
    }
    if (finished)
      out.put(
          "result",
          db.queryForMap(
              "select r.*,case when m.battle_id is not null then 'VOID' else r.status end"
                  + " effective_status from battle_result r left join battle_moderation m on"
                  + " m.battle_id=r.battle_id where r.battle_id=?",
              battle));
    return out;
  }

  public List<Map<String, Object>> active(UUID actor) {
    return db.queryForList("select * from battle_reservation where learner_id=?", actor);
  }

  @Transactional
  public void tick() {
    coordination();
    for (var q :
        db.queryForList("select distinct skill_id from battle_reservation where battle_id is null"))
      match(id(q, "skill_id"));
    for (var b :
        db.queryForList(
            "select * from battle_session where status<>'FINISHED' order by created_at limit 100"
                + " for update skip locked")) advance(b);
  }
}

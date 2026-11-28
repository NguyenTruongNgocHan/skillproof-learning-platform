package com.skillproof.backend.battle.infrastructure;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.skillproof.backend.common.domain.BusinessException;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/** PostgreSQL persistence for matchmaking, battle lifecycle, answers and skill ratings. */
@Repository
public class BattleJdbcRepository {
  private static final int READY_WINDOW_SECONDS = 30;
  private final JdbcTemplate jdbc;
  private final ObjectMapper json;

  public BattleJdbcRepository(JdbcTemplate jdbc, ObjectMapper json) {
    this.jdbc = jdbc;
    this.json = json;
  }

  public UUID enqueue(UUID userId, UUID skillId, double rating, String mode) {
    UUID battleId = jdbc.queryForObject(
        "insert into battle(mode,skill_id,status) values(?,?,'MATCHED') returning id",
        UUID.class, mode, skillId);
    return jdbc.queryForObject("""
        insert into battle_matchmaking_entry(
          user_id,skill_id,battle_id,status,rating_at_queue,expires_at,last_heartbeat_at
        ) values(?,?,?,'QUEUED',?,now()+interval '120 seconds',now()) returning id
        """, UUID.class, userId, skillId, battleId, rating);
  }

  public boolean activeSkill(UUID skillId) {
    return Boolean.TRUE.equals(jdbc.queryForObject(
        "select exists(select 1 from skill where id=? and active=true)", Boolean.class, skillId));
  }

  /**
   * Serializes queue matching with an advisory lock. Each queued row owns a placeholder
   * battle; the losing placeholder is closed after its queue row is moved to the winner.
   */
  public Map<String, Object> match(UUID userId, UUID queueEntryId, UUID skillId, String mode) {
    jdbc.execute("select pg_advisory_xact_lock(hashtext('skillproof-battle-matchmaking')::bigint)");
    List<Map<String, Object>> candidates = jdbc.queryForList("""
        select q.id,q.user_id,q.battle_id
          from battle_matchmaking_entry q
          join battle b on b.id=q.battle_id
         where q.status='QUEUED' and q.expires_at>now() and q.user_id<>?
           and q.skill_id=? and b.mode=? and b.status='MATCHED'
         order by q.queued_at,q.id
         for update of q,b skip locked limit 1
        """, userId, skillId, mode);
    if (candidates.isEmpty()) {
      return Map.of("queueEntryId", queueEntryId, "status", "QUEUED");
    }

    Map<String, Object> candidate = candidates.getFirst();
    UUID opponentId = (UUID) candidate.get("user_id");
    UUID opponentEntryId = (UUID) candidate.get("id");
    UUID opponentPlaceholderId = (UUID) candidate.get("battle_id");
    UUID battleId = jdbc.queryForObject(
        "select battle_id from battle_matchmaking_entry where id=? and user_id=? for update",
        UUID.class, queueEntryId, userId);

    jdbc.update("update battle set status='CANCELLED',ended_at=now() where id=? and status='MATCHED'",
        opponentPlaceholderId);
    int started = jdbc.update("""
        update battle set status='READY',ready_deadline_at=now()+(? * interval '1 second'),state_version=state_version+1
         where id=? and status='MATCHED' and skill_id=?
        """, READY_WINDOW_SECONDS, battleId, skillId);
    if (started != 1) {
      throw BusinessException.conflict("BATTLE_MATCH_RACE", "The matchmaking entry was already consumed");
    }

    jdbc.update("insert into battle_participant(battle_id,user_id) values(?,?),(?,?)",
        battleId, userId, battleId, opponentId);
    jdbc.update("""
        update battle_matchmaking_entry
           set battle_id=?,status='MATCHED',matched_at=now(),last_heartbeat_at=now()
         where id in (?,?) and status='QUEUED'
        """, battleId, queueEntryId, opponentEntryId);
    chooseQuestions(battleId, skillId);
    return Map.of("battleId", battleId, "opponentUserId", opponentId, "status", "READY");
  }

  public Map<String, Object> createPractice(UUID userId, UUID skillId, UUID queueEntryId) {
    UUID battleId = jdbc.queryForObject(
        "select battle_id from battle_matchmaking_entry where id=? and user_id=? for update",
        UUID.class, queueEntryId, userId);
    jdbc.update("""
        update battle set status='IN_PROGRESS',started_at=now(),state_version=state_version+1
         where id=? and mode='PRACTICE' and skill_id=? and status='MATCHED'
        """, battleId, skillId);
    jdbc.update("insert into battle_participant(battle_id,user_id) values(?,?)", battleId, userId);
    jdbc.update("update battle_matchmaking_entry set status='MATCHED',matched_at=now() where id=?",
        queueEntryId);
    chooseQuestions(battleId, skillId);
    return Map.of("battleId", battleId, "status", "MATCHED", "mode", "PRACTICE");
  }

  private void chooseQuestions(UUID battleId, UUID skillId) {
    List<UUID> questionVersions = jdbc.query("""
        select distinct version.id
          from question_version version
          join question q on q.id=version.question_id
          join question_version_skill qvs on qvs.question_version_id=version.id
         where q.status='APPROVED' and q.visibility='PUBLIC'
           and version.status='APPROVED' and qvs.skill_id=?
         order by random() limit 5
        """, (rs, row) -> rs.getObject(1, UUID.class), skillId);
    if (questionVersions.size() < 5) {
      throw BusinessException.conflict("BATTLE_QUESTION_POOL_TOO_SMALL",
          "At least five approved public questions are required for this skill");
    }
    int position = 1;
    for (UUID questionVersionId : questionVersions) {
      jdbc.update("insert into battle_question(battle_id,question_version_id,position) values(?,?,?)",
          battleId, questionVersionId, position++);
    }
  }

  public Map<String, Object> queueEntry(UUID userId, UUID id) {
    return jdbc.queryForMap("""
        select id,status,battle_id,skill_id,queued_at,matched_at,expires_at
          from battle_matchmaking_entry where id=? and user_id=?
        """, id, userId);
  }

  public boolean ready(UUID battleId, UUID userId) {
    Map<String, Object> battle = lockBattle(battleId);
    String status = String.valueOf(battle.get("status"));
    if ("IN_PROGRESS".equals(status)) return true;
    if (!"READY".equals(status)) {
      throw BusinessException.conflict("BATTLE_NOT_READY", "This battle is no longer accepting ready confirmations");
    }
    int changed = jdbc.update("""
        update battle_participant set ready_at=coalesce(ready_at,now()),last_seen_at=now(),
               connection_state='CONNECTED',disconnected_at=null,reconnect_deadline_at=null
         where battle_id=? and user_id=?
        """, battleId, userId);
    if (changed != 1) {
      throw BusinessException.forbidden("BATTLE_PARTICIPANT_REQUIRED", "Only participants can ready up");
    }
    Boolean allReady = jdbc.queryForObject("""
        select count(*)=2 and count(*) filter(where ready_at is null)=0
          from battle_participant where battle_id=?
        """, Boolean.class, battleId);
    if (Boolean.TRUE.equals(allReady)) {
      jdbc.update("""
          update battle set status='IN_PROGRESS',started_at=now(),countdown_started_at=now(),
                 ready_deadline_at=null,state_version=state_version+1
           where id=? and status='READY'
          """, battleId);
    }
    return Boolean.TRUE.equals(allReady);
  }

  public void touch(UUID userId) {
    jdbc.update("""
        update battle_participant p set last_seen_at=now(),connection_state='CONNECTED',
               disconnected_at=null,reconnect_deadline_at=null
          from battle b where p.battle_id=b.id and p.user_id=?
            and b.status in ('READY','IN_PROGRESS')
        """, userId);
    jdbc.update("""
        update battle_matchmaking_entry set last_heartbeat_at=now(),expires_at=now()+interval '120 seconds'
         where user_id=? and status='QUEUED'
        """, userId);
  }

  public void disconnected(UUID userId) {
    jdbc.update("""
        update battle_participant p set connection_state='DISCONNECTED',disconnected_at=now(),
               reconnect_deadline_at=now()+interval '30 seconds'
          from battle b where p.battle_id=b.id and p.user_id=?
            and b.status in ('READY','IN_PROGRESS') and p.connection_state='CONNECTED'
        """, userId);
  }

  public List<Map<String, Object>> activeBattles(UUID userId) {
    return jdbc.queryForList("""
        select b.id battle_id,b.status from battle b
        join battle_participant p on p.battle_id=b.id
        where p.user_id=? and b.status in ('READY','IN_PROGRESS') order by b.created_at desc
        """, userId);
  }

  public List<Map<String, Object>> activeQueue(UUID userId) {
    return jdbc.queryForList("""
        select id queue_entry_id,status,battle_id,skill_id,queued_at,matched_at,expires_at
          from battle_matchmaking_entry where user_id=? and status='QUEUED'
         order by queued_at desc limit 1
        """, userId);
  }

  public int expireStaleBattles() {
    jdbc.update("""
        update battle set status='EXPIRED',ended_at=now(),state_version=state_version+1
         where status='READY' and ready_deadline_at<=now()
        """);
    int expired = jdbc.update("""
        update battle set status='EXPIRED',ended_at=now(),state_version=state_version+1
         where status='IN_PROGRESS' and exists (
           select 1 from battle_participant p where p.battle_id=battle.id
             and p.connection_state='DISCONNECTED' and p.reconnect_deadline_at<=now()
         )
        """);
    jdbc.update("""
        update battle_participant p set outcome='ABANDONED',connection_state='ABANDONED'
         from battle b where p.battle_id=b.id and b.status='EXPIRED' and p.outcome is null
        """);
    jdbc.update("""
        update battle_matchmaking_entry set status='EXPIRED'
         where status='MATCHED' and battle_id in (select id from battle where status='EXPIRED')
        """);
    jdbc.update("""
        update battle set status='CANCELLED',ended_at=now()
         where status='MATCHED' and not exists (
           select 1 from battle_matchmaking_entry q where q.battle_id=battle.id and q.status='QUEUED'
         ) and not exists (select 1 from battle_participant p where p.battle_id=battle.id)
        """);
    jdbc.update("""
        update battle_matchmaking_entry set status='EXPIRED'
         where status='QUEUED' and expires_at is not null and expires_at<=now()
        """);
    return expired;
  }

  public boolean hasAnsweredAll(UUID battleId) {
    return Boolean.TRUE.equals(jdbc.queryForObject("""
        select (select count(*) from battle_answer a
                  join battle_question q on q.id=a.battle_question_id where q.battle_id=?)
               = (select count(*) from battle_question where battle_id=?)
                 * (select count(*) from battle_participant where battle_id=?)
        """, Boolean.class, battleId, battleId, battleId));
  }

  public List<Map<String, Object>> scores(UUID battleId) {
    return jdbc.queryForList("""
        select p.user_id,coalesce(sum(case when a.is_correct then q.points else 0 end),0) score
          from battle_participant p
          left join battle_question q on q.battle_id=p.battle_id
          left join battle_answer a on a.battle_question_id=q.id and a.user_id=p.user_id
         where p.battle_id=? group by p.user_id order by score desc,p.user_id
        """, battleId);
  }

  public double currentRating(UUID userId, UUID skillId) {
    return jdbc.query("select rating from player_skill_rating where user_id=? and skill_id=?",
        (rs, row) -> rs.getDouble(1), userId, skillId).stream().findFirst().orElse(1000d);
  }

  public UUID participant(UUID battleId, UUID userId) {
    return jdbc.query("select user_id from battle_participant where battle_id=? and user_id=?",
        (rs, row) -> rs.getObject(1, UUID.class), battleId, userId).stream().findFirst().orElse(null);
  }

  public List<UUID> correctOptions(UUID questionVersionId) {
    return jdbc.query("select id from question_option where question_version_id=? and is_correct order by id",
        (rs, row) -> rs.getObject(1, UUID.class), questionVersionId);
  }

  public boolean optionBelongs(UUID questionVersionId, UUID optionId) {
    return Boolean.TRUE.equals(jdbc.queryForObject("""
        select exists(select 1 from question_option where question_version_id=? and id=?)
        """, Boolean.class, questionVersionId, optionId));
  }

  public void cancelQueue(UUID userId, UUID queueEntryId) {
    jdbc.update("""
        update battle set status='CANCELLED',ended_at=now()
         where id=(select battle_id from battle_matchmaking_entry
                   where id=? and user_id=? and status='QUEUED') and status='MATCHED'
        """, queueEntryId, userId);
    jdbc.update("update battle_matchmaking_entry set status='CANCELLED' where id=? and user_id=? and status='QUEUED'",
        queueEntryId, userId);
  }

  public UUID questionVersion(UUID battleQuestionId) {
    return jdbc.queryForObject("select question_version_id from battle_question where id=?",
        UUID.class, battleQuestionId);
  }

  public boolean questionBelongsToBattle(UUID battleId, UUID battleQuestionId) {
    return Boolean.TRUE.equals(jdbc.queryForObject("""
        select exists(select 1 from battle_question where id=? and battle_id=?)
        """, Boolean.class, battleQuestionId, battleId));
  }

  public Map<String, Object> lockBattle(UUID battleId) {
    return jdbc.queryForMap("select * from battle where id=? for update", battleId);
  }

  public void answer(UUID battleQuestionId, UUID userId, List<UUID> selectedOptionIds,
      boolean correct, Integer responseMs) {
    try {
      jdbc.update("""
          insert into battle_answer(battle_question_id,user_id,answer_snapshot,is_correct,response_ms)
          values(?,?,?::jsonb,?,?)
          """, battleQuestionId, userId, encodeAnswer(selectedOptionIds), correct, responseMs);
    } catch (org.springframework.dao.DuplicateKeyException exception) {
      throw BusinessException.conflict("BATTLE_ANSWER_ALREADY_SUBMITTED", "This answer has already been submitted");
    }
  }

  private String encodeAnswer(List<UUID> selectedOptionIds) {
    try {
      return json.writeValueAsString(Map.of("selectedOptionIds", selectedOptionIds));
    } catch (Exception exception) {
      throw new IllegalStateException("Could not encode the battle answer", exception);
    }
  }

  public List<Map<String, Object>> questionSet(UUID battleId) {
    List<Map<String, Object>> questions = jdbc.queryForList("""
        select bq.id,bq.position,bq.points,qv.id question_version_id,qv.stem,qv.difficulty
          from battle_question bq
          join question_version qv on qv.id=bq.question_version_id
         where bq.battle_id=? order by bq.position
        """, battleId);
    for (Map<String, Object> question : questions) {
      question.put("options", jdbc.queryForList("""
          select id,position,body from question_option
           where question_version_id=? order by position
          """, question.get("question_version_id")));
      question.remove("question_version_id");
    }
    return questions;
  }

  public Map<String, Object> battle(UUID battleId) {
    return jdbc.queryForMap("select * from battle where id=?", battleId);
  }

  public List<Map<String, Object>> participants(UUID battleId) {
    return jdbc.queryForList("""
        select p.user_id,p.ready_at,p.connection_state,p.last_seen_at,p.final_score,
               coalesce(p.final_score,sum(case when a.is_correct then q.points else 0 end),0) score,
               p.outcome
          from battle_participant p
          left join battle_question q on q.battle_id=p.battle_id
          left join battle_answer a on a.battle_question_id=q.id and a.user_id=p.user_id
         where p.battle_id=? group by p.battle_id,p.user_id
        """, battleId);
  }

  public List<Map<String, Object>> answersByUser(UUID battleId, UUID userId) {
    return jdbc.queryForList("""
        select q.position,a.answer_snapshot::text selected_options_json,a.submitted_at
          from battle_answer a
          join battle_question q on q.id=a.battle_question_id
         where q.battle_id=? and a.user_id=? order by q.position
        """, battleId, userId);
  }

  public void finish(UUID battleId, List<Map<String, Object>> resultRows) {
    for (Map<String, Object> participant : resultRows) {
      jdbc.update("""
          update battle_participant set final_score=?,outcome=?
           where battle_id=? and user_id=?
          """, participant.get("score"), participant.get("outcome"), battleId, participant.get("userId"));
    }
    jdbc.update("""
        update battle set status='COMPLETED',ended_at=now(),state_version=state_version+1
         where id=? and status='IN_PROGRESS'
        """, battleId);
  }

  public void rating(UUID battleId, UUID skillId, UUID userId, double before, double after,
      String outcome) {
    int inserted = jdbc.update("""
        insert into player_rating_event(user_id,battle_id,skill_id,rating_before,rating_after,rating_delta)
        values(?,?,?,?,?,?) on conflict(user_id,battle_id) do nothing
        """, userId, battleId, skillId, before, after, after - before);
    if (inserted == 1) {
      jdbc.update("""
          insert into player_skill_rating(user_id,skill_id,rating,games_played,wins,updated_at)
          values(?,?,?,1,?,now())
          on conflict(user_id,skill_id) do update set
            rating=excluded.rating,
            games_played=player_skill_rating.games_played+1,
            wins=player_skill_rating.wins+excluded.wins,
            updated_at=now()
          """, userId, skillId, after, "WIN".equals(outcome) ? 1 : 0);
    }
  }

  public List<Map<String, Object>> scoreboard(UUID battleId) {
    return jdbc.queryForList("""
        select user_id,final_score,outcome from battle_participant
         where battle_id=? order by final_score desc nulls last,user_id
        """, battleId);
  }
}

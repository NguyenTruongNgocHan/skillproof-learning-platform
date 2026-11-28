package com.skillproof.backend.battle.infrastructure;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/** Read model for a learner's global ranked rating and its immutable event history. */
@Repository
public class BattleRatingJdbcRepository {
  private final JdbcTemplate jdbc;
  public BattleRatingJdbcRepository(JdbcTemplate jdbc) { this.jdbc=jdbc; }

  public Map<String,Object> current(UUID learner) {
    return jdbc.queryForMap("select coalesce((select rating_after from player_rating_event where user_id=? order by calculated_at desc,id desc limit 1),1000)::numeric(10,2) rating,(select count(*) from player_rating_event where user_id=?) games_rated,(select max(calculated_at) from player_rating_event where user_id=?) last_updated",learner,learner,learner);
  }

  public List<Map<String,Object>> history(UUID learner,int limit,int offset) {
    return jdbc.queryForList("select r.id rating_event_id,r.battle_id,r.rating_before,r.rating_after,r.rating_delta,r.calculated_at,p.outcome,p.final_score from player_rating_event r join battle_participant p on p.battle_id=r.battle_id and p.user_id=r.user_id where r.user_id=? order by r.calculated_at desc,r.id desc limit ? offset ?",learner,limit,offset);
  }
}

package com.skillproof.backend.community.application;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class CommunityAttemptTimeoutWorker {
  private final JdbcTemplate db;

  public CommunityAttemptTimeoutWorker(JdbcTemplate db) {
    this.db = db;
  }

  @Scheduled(fixedDelay = 5000)
  public void tick() {
    db.update(
        "update community_attempt a set"
            + " finished_at=clock_timestamp(),score_percent=coalesce((select 100*count(*)"
            + " filter(where o.correct)/nullif((select count(*) from community_question q where"
            + " q.revision_id=a.revision_id),0) from community_answer x join question_option o on"
            + " o.id=x.selected_option_id where x.attempt_id=a.id),0) where a.finished_at is null"
            + " and a.deadline_at<=clock_timestamp()");
  }
}

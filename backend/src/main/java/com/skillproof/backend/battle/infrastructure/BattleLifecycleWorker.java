package com.skillproof.backend.battle.infrastructure;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Expires abandoned matchmaking entries, expired ready windows and reconnect windows. */
@Component
public class BattleLifecycleWorker {
  private final BattleJdbcRepository battles;

  public BattleLifecycleWorker(BattleJdbcRepository battles) {
    this.battles = battles;
  }

  @Scheduled(fixedDelayString = "${skillproof.battle.lifecycle-poll-ms:5000}")
  @Transactional
  public void expireStaleBattles() {
    battles.expireStaleBattles();
  }
}

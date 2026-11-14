package com.skillproof.backend.realtime.domain;

import java.time.Instant;

public final class BattleRules {
  private BattleRules() {}

  public static int round(Instant starts, Instant now, int seconds) {
    if (seconds <= 0) throw new IllegalArgumentException("Positive round duration required");
    if (now.isBefore(starts)) return 0;
    return Math.toIntExact(java.time.Duration.between(starts, now).getSeconds() / seconds) + 1;
  }

  public static int ratingDelta(int own, int other, double outcome, int k) {
    double expected = 1.0 / (1.0 + Math.pow(10.0, (other - own) / 400.0));
    return (int) Math.round(k * (outcome - expected));
  }

  public static String season(Instant now) {
    var date = now.atZone(java.time.ZoneOffset.UTC);
    return date.getYear() + "-Q" + ((date.getMonthValue() - 1) / 3 + 1);
  }
}

package com.skillproof.backend.realtime.contract;

import java.time.Duration;

public final class RealtimeTransport {
  public static final String PATH = "/ws/realtime";
  public static final int TICKET_TTL_SECONDS = 60;
  public static final Duration TICKET_TTL = Duration.ofSeconds(TICKET_TTL_SECONDS);

  private RealtimeTransport() {}
}

package com.skillproof.backend.operations.infrastructure;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class OutboxRelay {
  private final JdbcTemplate jdbc;
  private final ObjectMapper mapper;
  private final ApplicationEventPublisher events;
  public OutboxRelay(JdbcTemplate jdbc, ObjectMapper mapper, ApplicationEventPublisher events) {
    this.jdbc = jdbc; this.mapper = mapper; this.events = events;
  }

  @Scheduled(fixedDelayString = "${outbox.poll-ms:1000}")
  @Transactional
  public void relayPending() {
    var rows = jdbc.query(
        "select id,event_type,aggregate_type,aggregate_id,payload::text from outbox_event "
            + "where status='PENDING' order by created_at limit 100 for update skip locked",
        (rs, rowNum) -> new OutboxRecord(
            rs.getObject("id", UUID.class), rs.getString("event_type"),
            rs.getString("aggregate_type"), rs.getObject("aggregate_id", UUID.class),
            rs.getString("payload")));
    for (var row : rows) dispatch(row);
  }

  private void dispatch(OutboxRecord row) {
    try {
      Object payload = mapper.readTree(row.payload());
      events.publishEvent(new OutboxMessage(
          row.id(), row.eventType(), row.aggregateType(), row.aggregateId(), payload));
      jdbc.update(
          "update outbox_event set status='PUBLISHED',published_at=now(),attempts=attempts+1 where id=?",
          row.id());
    } catch (Exception failure) {
      jdbc.update(
          "update outbox_event set attempts=attempts+1, "
              + "status=case when attempts+1>=10 then 'FAILED' else 'PENDING' end where id=?",
          row.id());
    }
  }

  private record OutboxRecord(UUID id, String eventType, String aggregateType,
      UUID aggregateId, String payload) {}
  public record OutboxMessage(UUID id, String eventType, String aggregateType,
      UUID aggregateId, Object payload) {}
}

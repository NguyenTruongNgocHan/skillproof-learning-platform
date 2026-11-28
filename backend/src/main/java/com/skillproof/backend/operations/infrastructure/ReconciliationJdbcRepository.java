package com.skillproof.backend.operations.infrastructure;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/** Persistence for externally detected mismatches and their administrative resolution. */
@Repository
public class ReconciliationJdbcRepository {
  private final JdbcTemplate jdbc;
  private final ObjectMapper json;

  public ReconciliationJdbcRepository(JdbcTemplate jdbc,ObjectMapper json) {
    this.jdbc=jdbc;
    this.json=json;
  }

  public UUID recordPaymentMismatch(String reference,UUID transaction,Map<String,Object> safeSnapshot) {
    try {
      String payload=json.writeValueAsString(safeSnapshot);
      return jdbc.query("""
          insert into external_reconciliation_event(provider,external_reference,local_entity_type,local_entity_id,status,external_snapshot)
          select 'PAYMENT',?,'PAYMENT_TRANSACTION',?,'MISMATCH',?::jsonb
          where not exists(select 1 from external_reconciliation_event where provider='PAYMENT'
            and external_reference is not distinct from ? and local_entity_id is not distinct from ?
            and status in('OPEN','MISMATCH') and detected_at>now()-interval '1 day')
          returning id
          """,ps->{ps.setString(1,reference);ps.setObject(2,transaction);ps.setString(3,payload);ps.setString(4,reference);ps.setObject(5,transaction);},rs->rs.next()?rs.getObject(1,UUID.class):null);
    } catch(Exception exception) {
      throw new IllegalStateException("Could not record payment reconciliation mismatch",exception);
    }
  }

  public List<Map<String,Object>> search(String provider,String status,int limit,int offset) {
    return jdbc.queryForList("select id,provider,external_reference,local_entity_type,local_entity_id,status,external_snapshot,resolution,detected_at,resolved_at from external_reconciliation_event where (?::varchar is null or provider=?) and (?::varchar is null or status=?) order by detected_at desc,id desc limit ? offset ?",provider,provider,status,status,limit,offset);
  }

  public boolean exists(UUID id) { return Boolean.TRUE.equals(jdbc.queryForObject("select exists(select 1 from external_reconciliation_event where id=?)",Boolean.class,id)); }
  public int resolve(UUID id,String resolution) { return jdbc.update("update external_reconciliation_event set status='RESOLVED',resolution=?,resolved_at=now() where id=? and status in('OPEN','MISMATCH')",resolution,id); }
}

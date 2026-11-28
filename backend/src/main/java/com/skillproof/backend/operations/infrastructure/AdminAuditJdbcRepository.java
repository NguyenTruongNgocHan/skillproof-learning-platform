package com.skillproof.backend.operations.infrastructure;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/** Read-only administrative queries over the security audit source of truth. */
@Repository
public class AdminAuditJdbcRepository {
  private final JdbcTemplate jdbc;

  public AdminAuditJdbcRepository(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  public List<Map<String,Object>> search(UUID userId,String eventType,String outcome,String subject,
      Instant from,Instant to,int limit,int offset) {
    return jdbc.queryForList("""
        select e.id,e.user_account_id,u.email,e.event_type,e.outcome,e.subject,e.ip_address,
               e.user_agent,e.details,e.occurred_at
        from security_audit_event e left join user_account u on u.id=e.user_account_id
        where (?::uuid is null or e.user_account_id=?)
          and (?::varchar is null or e.event_type=?)
          and (?::varchar is null or e.outcome=?)
          and (?::varchar is null or e.subject ilike '%'||?||'%')
          and (?::timestamptz is null or e.occurred_at>=?)
          and (?::timestamptz is null or e.occurred_at<?)
        order by e.occurred_at desc,e.id desc limit ? offset ?
        """,userId,userId,eventType,eventType,outcome,outcome,subject,subject,from,from,to,to,limit,offset);
  }
}

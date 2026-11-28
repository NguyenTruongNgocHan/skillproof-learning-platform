package com.skillproof.backend.identity.infrastructure;

import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class CurrentAccountProfileJdbcRepository {
  private final JdbcTemplate jdbc;
  public CurrentAccountProfileJdbcRepository(JdbcTemplate jdbc) { this.jdbc = jdbc; }

  public Map<String, Object> find(UUID userId) {
    return jdbc.queryForMap("select id,email,display_name,role,status,locale,timezone,headline,bio,created_at,updated_at from user_account where id=?", userId);
  }

  public int update(UUID userId, String displayName, String locale, String timezone) {
    return jdbc.update("update user_account set display_name=?,locale=?,timezone=?,updated_at=now() where id=? and status='ACTIVE'",
        displayName, locale, timezone, userId);
  }
}

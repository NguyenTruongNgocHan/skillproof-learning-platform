package com.skillproof.backend.discovery.infrastructure;

import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class SkillCatalogJdbcRepository {
  private final JdbcTemplate jdbc;

  public SkillCatalogJdbcRepository(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  public List<Map<String, Object>> activeSkills() {
    return jdbc.queryForList("""
        select s.id, s.code, s.name, s.description, d.id domain_id, d.code domain_code, d.name domain_name
        from skill s join skill_domain d on d.id=s.domain_id
        where s.active=true and d.active=true
        order by d.name, s.name
        """);
  }
}

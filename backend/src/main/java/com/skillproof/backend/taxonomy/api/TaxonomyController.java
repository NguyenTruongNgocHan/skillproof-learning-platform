package com.skillproof.backend.taxonomy.api;

import static com.skillproof.backend.common.feature.FeatureSupport.*;

import com.skillproof.backend.identity.contract.IdentityAccessQuery;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/taxonomy")
public class TaxonomyController {
  private final JdbcTemplate db;
  private final IdentityAccessQuery users;

  public TaxonomyController(JdbcTemplate d, IdentityAccessQuery u) {
    db = d;
    users = u;
  }

  public record Entry(String code, String name, UUID domainId) {}

  @GetMapping
  public Map<String, Object> list() {
    return Map.of(
        "domains",
        db.queryForList("select * from skill_domain where active order by code"),
        "skills",
        db.queryForList("select * from skill where active order by code"));
  }

  @PostMapping("/domains")
  public UUID domain(Authentication a, @RequestBody Entry e) {
    allow(users.isActiveAdmin((UUID) a.getPrincipal()));
    UUID id = UUID.randomUUID();
    db.update(
        "insert into skill_domain(id,code,name) values(?,?,?)",
        id,
        text(e.code(), 80),
        text(e.name(), 180));
    return id;
  }

  @PostMapping("/skills")
  public UUID skill(Authentication a, @RequestBody Entry e) {
    allow(users.isActiveAdmin((UUID) a.getPrincipal()));
    UUID id = UUID.randomUUID();
    db.update(
        "insert into skill(id,domain_id,code,name) values(?,?,?,?)",
        id,
        e.domainId(),
        text(e.code(), 100),
        text(e.name(), 180));
    return id;
  }
}

package com.skillproof.backend.freeze;

import static org.assertj.core.api.Assertions.assertThat;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

/** Checks the complete current baseline rather than assertions copied from the old schema. */
@SpringBootTest
@ActiveProfiles({"test", "postgres-test"})
@EnabledIfEnvironmentVariable(named = "POSTGRES_IT_ENABLED", matches = "true")
class PostgreSqlSchemaIntegrationTest {
  @Autowired Flyway flyway;
  @Autowired JdbcTemplate jdbc;

  @Test
  void allCurrentMigrationsApplyAndCoreTablesExist() {
    flyway.validate();
    assertThat(flyway.info().applied()).hasSize(16);
    Integer coreTables = jdbc.queryForObject(
        "select count(*) from information_schema.tables where table_schema=current_schema() "
            + "and table_type='BASE TABLE' and table_name in "
            + "('user_account','organization','organization_membership','media_asset',"
            + "'library_resource','course','course_version','enrollment','assignment',"
            + "'question','assessment','payment_order','certificate','battle','community_content')",
        Integer.class);
    assertThat(coreTables).isEqualTo(15);
  }
}

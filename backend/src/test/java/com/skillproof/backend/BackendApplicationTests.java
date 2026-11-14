package com.skillproof.backend;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

@org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable(
    named = "POSTGRES_IT_ENABLED",
    matches = "true")
@SpringBootTest
@ActiveProfiles({"test", "postgres-test"})
class BackendApplicationTests {

  @Test
  void contextLoads() {}
}

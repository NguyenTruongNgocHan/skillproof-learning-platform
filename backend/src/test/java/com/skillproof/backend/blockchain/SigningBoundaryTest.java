package com.skillproof.backend.blockchain;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.*;
import java.util.*;
import org.junit.jupiter.api.Test;

class SigningBoundaryTest {
  @Test
  void backendBlockchainModuleHasNoPrivateKeySigningCapability() throws Exception {
    var root = Path.of("src/main/java/com/skillproof/backend/blockchain");
    try (var paths = Files.walk(root)) {
      for (var p : paths.filter(x -> x.toString().endsWith(".java")).toList()) {
        String s = Files.readString(p);
        for (String forbidden :
            List.of(
                "RawTransactionManager",
                "Credentials.create(",
                "ethSendRawTransaction",
                "BLOCKCHAIN_ISSUER_PRIVATE_KEY",
                "BLOCKCHAIN_ADMIN_PRIVATE_KEY"))
          assertFalse(
              s.contains(forbidden), p + " contains server signing capability " + forbidden);
      }
    }
  }
}

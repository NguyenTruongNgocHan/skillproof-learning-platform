package com.skillproof.backend.blockchain;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.skillproof.backend.blockchain.application.CredentialProofWorker;
import com.skillproof.backend.blockchain.contract.CredentialProofPort;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;

class WalletReconciliationTest {
  @Test
  void anotherConfirmedAttemptCannotSupersedeItsOwnActiveBinding() {
    scenario("ACTIVE", true);
  }

  @Test
  void historicalReceiptCannotSupersedeNewerActiveBinding() {
    scenario("SUPERSEDED", false);
  }

  @SuppressWarnings("unchecked")
  private void scenario(String bindingStatus, boolean activate) {
    var db = mock(JdbcTemplate.class);
    var chain = mock(CredentialProofPort.class);
    var manager = mock(PlatformTransactionManager.class);
    when(manager.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
    var worker =
        new CredentialProofWorker(
            db, mock(javax.sql.DataSource.class), mock(ObjectProvider.class), manager);
    UUID binding = UUID.randomUUID(), org = UUID.randomUUID();
    var attempt = new HashMap<String, Object>();
    attempt.put("attempt_id", UUID.randomUUID());
    attempt.put("id", UUID.randomUUID());
    attempt.put("binding_id", binding);
    attempt.put("transaction_hash", "0xtransaction");
    attempt.put("chain_id", 31337L);
    attempt.put("contract_address", "0xregistry");
    attempt.put("expected_signer", "0xwallet");
    attempt.put("calldata", "0xinput");
    when(db.queryForList(anyString())).thenReturn(List.of(attempt));
    when(db.queryForMap(anyString(), any(Object[].class)))
        .thenAnswer(
            invocation -> {
              String sql = invocation.getArgument(0);
              if (sql.startsWith("select *"))
                return Map.of("id", binding, "organization_id", org, "wallet_address", "0xwallet");
              if (sql.startsWith("select status")) return Map.of("status", bindingStatus);
              return Map.of("id", org);
            });
    when(chain.chainId()).thenReturn(31337L);
    when(chain.contractAddress()).thenReturn("0xregistry");
    when(chain.transactionMatches(anyString(), anyString(), anyString())).thenReturn(true);
    when(chain.confirmed(anyString())).thenReturn(true);
    when(chain.signer(anyString())).thenReturn("0xwallet");
    ReflectionTestUtils.invokeMethod(worker, "attempts", chain);
    if (activate)
      verify(db)
          .update(
              contains("status='ACTIVE' and id<>?"),
              eq(org),
              eq(31337L),
              eq("0xregistry"),
              eq(binding));
    else verify(db, never()).update(contains("status='SUPERSEDED'"), any(Object[].class));
  }
}

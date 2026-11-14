package com.skillproof.backend.blockchain;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.skillproof.backend.blockchain.application.OrganizationWalletService;
import com.skillproof.backend.blockchain.contract.CredentialProofPort;
import com.skillproof.backend.identity.contract.IdentityAccessQuery;
import com.skillproof.backend.operations.contract.ActivityJournal;
import com.skillproof.backend.organization.contract.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;

class OrganizationWalletAuthorityTest {
  @Test
  void memberCannotLinkWalletWithoutOwnerAuthority() {
    var users = mock(IdentityAccessQuery.class);
    var owners = mock(OrganizationApplicationAccessQuery.class);
    var db = mock(JdbcTemplate.class);
    UUID actor = UUID.randomUUID(), org = UUID.randomUUID();
    when(users.isActiveOrganizer(actor)).thenReturn(true);
    @SuppressWarnings("unchecked")
    ObjectProvider<CredentialProofPort> gateway = mock(ObjectProvider.class);
    var service =
        new OrganizationWalletService(
            db,
            users,
            owners,
            mock(OrganizationAuthorityQuery.class),
            mock(ScopedAuthorityQuery.class),
            mock(ActivityJournal.class),
            gateway);
    assertThrows(
        AccessDeniedException.class,
        () -> service.challenge(actor, org, "0x1111111111111111111111111111111111111111"));
    verifyNoInteractions(db, gateway);
  }

  @Test
  void learnerCannotApproveWalletOrSuspendIssuer() {
    var db = mock(JdbcTemplate.class);
    var users = mock(IdentityAccessQuery.class);
    @SuppressWarnings("unchecked")
    ObjectProvider<CredentialProofPort> gateway = mock(ObjectProvider.class);
    var service =
        new OrganizationWalletService(
            db,
            users,
            mock(OrganizationApplicationAccessQuery.class),
            mock(OrganizationAuthorityQuery.class),
            mock(ScopedAuthorityQuery.class),
            mock(ActivityJournal.class),
            gateway);
    assertThrows(
        AccessDeniedException.class,
        () -> service.authorize(UUID.randomUUID(), UUID.randomUUID(), "approve"));
    assertThrows(
        AccessDeniedException.class,
        () -> service.suspend(UUID.randomUUID(), UUID.randomUUID(), "suspend"));
    verifyNoInteractions(db, gateway);
  }
}

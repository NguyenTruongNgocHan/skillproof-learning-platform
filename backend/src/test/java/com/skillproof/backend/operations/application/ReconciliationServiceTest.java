package com.skillproof.backend.operations.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.skillproof.backend.common.domain.BusinessException;
import com.skillproof.backend.identity.domain.AccountStatus;
import com.skillproof.backend.identity.domain.AuthenticatedActor;
import com.skillproof.backend.identity.domain.UserRole;
import com.skillproof.backend.operations.infrastructure.ReconciliationJdbcRepository;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ReconciliationServiceTest {
  private final ReconciliationJdbcRepository repository = mock(ReconciliationJdbcRepository.class);
  private final ReconciliationService service = new ReconciliationService(repository);

  @Test
  void adminSearchNormalizesFiltersAndBoundsPageSize() {
    var admin = actor(UserRole.ADMIN);
    when(repository.search("PAYMENT", "MISMATCH", 200, 0)).thenReturn(List.of(Map.of("status", "MISMATCH")));

    var result = service.search(admin, " payment ", " mismatch ", 500, -10);

    assertEquals(1, result.size());
    verify(repository).search("PAYMENT", "MISMATCH", 200, 0);
  }

  @Test
  void rejectsNonAdminSearchAndUnsupportedStatus() {
    BusinessException roleError = assertThrows(BusinessException.class,
        () -> service.search(actor(UserRole.LEARNER), null, null, 50, 0));
    assertEquals("ADMIN_REQUIRED", roleError.code());

    BusinessException filterError = assertThrows(BusinessException.class,
        () -> service.search(actor(UserRole.ADMIN), null, "PENDING", 50, 0));
    assertEquals("INVALID_STATUS", filterError.code());
  }

  @Test
  void resolutionMustTargetAnOpenEventAndIncludeReason() {
    UUID event = UUID.randomUUID();
    when(repository.exists(event)).thenReturn(true);
    when(repository.resolve(event, "Investigated and corrected")).thenReturn(1);

    service.resolve(actor(UserRole.ADMIN), event, " Investigated and corrected ");
    verify(repository).resolve(event, "Investigated and corrected");

    when(repository.resolve(event, "again")).thenReturn(0);
    BusinessException closed = assertThrows(BusinessException.class,
        () -> service.resolve(actor(UserRole.ADMIN), event, "again"));
    assertEquals("RECONCILIATION_EVENT_CLOSED", closed.code());
  }

  private AuthenticatedActor actor(UserRole role) {
    return new AuthenticatedActor(UUID.randomUUID(), null, "user@example.test", role, AccountStatus.ACTIVE);
  }
}

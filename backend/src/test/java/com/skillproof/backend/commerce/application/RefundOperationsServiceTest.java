package com.skillproof.backend.commerce.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.mock;

import com.skillproof.backend.common.domain.BusinessException;
import com.skillproof.backend.commerce.infrastructure.RefundJdbcRepository;
import com.skillproof.backend.identity.domain.AccountStatus;
import com.skillproof.backend.identity.domain.AuthenticatedActor;
import com.skillproof.backend.identity.domain.UserRole;
import com.skillproof.backend.organization.application.PermissionService;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class RefundOperationsServiceTest {
  private final RefundJdbcRepository repository=mock(RefundJdbcRepository.class);
  private final PermissionService permissions=mock(PermissionService.class);

  @Test
  void learnerMayRequestOnlyTheirOwnEligibleRefund() {
    UUID learnerId=UUID.randomUUID(),transactionId=UUID.randomUUID(),refundId=UUID.randomUUID();
    var actor=new AuthenticatedActor(learnerId,null,"learner@example.test",UserRole.LEARNER,AccountStatus.ACTIVE);
    when(repository.transactionContext(transactionId)).thenReturn(Map.of("learner_id",learnerId,
        "transaction_status","SUCCEEDED","provider","ZALOPAY","provider_reference","provider-ref"));
    when(repository.activeRefundId(transactionId)).thenReturn(null);
    when(repository.createLearnerRequest(transactionId,learnerId,"duplicate charge")).thenReturn(refundId);
    when(repository.refundState(refundId)).thenReturn(Map.of(
        "id",refundId,"status","REQUESTED","review_status","PENDING","amount_minor",0L));

    Map<String,Object> result=new RefundOperationsService(repository,permissions)
        .requestLearnerRefund(actor,transactionId," duplicate charge ");

    assertEquals(refundId,result.get("id"));
    assertEquals("REQUESTED",result.get("status"));
    verify(repository).createLearnerRequest(transactionId,learnerId,"duplicate charge");
  }

  @Test
  void learnerCannotRequestRefundForAnotherLearnerAndNoRefundIsCreated() {
    UUID learnerId=UUID.randomUUID(),transactionId=UUID.randomUUID();
    var actor=new AuthenticatedActor(learnerId,null,"learner@example.test",UserRole.LEARNER,AccountStatus.ACTIVE);
    when(repository.transactionContext(transactionId)).thenReturn(Map.of("learner_id",UUID.randomUUID(),
        "transaction_status","SUCCEEDED","provider","ZALOPAY","provider_reference","provider-ref"));

    BusinessException error=assertThrows(BusinessException.class,()->
        new RefundOperationsService(repository,permissions).requestLearnerRefund(actor,transactionId,"reason"));

    assertEquals("PAYMENT_OWNER_REQUIRED",error.code());
    verify(repository,never()).createLearnerRequest(transactionId,learnerId,"reason");
  }

  @Test
  void learnerCannotRefundUnsuccessfulOrUnsupportedProviderTransaction() {
    UUID learnerId=UUID.randomUUID(),transactionId=UUID.randomUUID();
    var actor=new AuthenticatedActor(learnerId,null,"learner@example.test",UserRole.LEARNER,AccountStatus.ACTIVE);
    when(repository.transactionContext(transactionId)).thenReturn(Map.of("learner_id",learnerId,
        "transaction_status","PENDING","provider","ZALOPAY","provider_reference","provider-ref"));
    when(repository.activeRefundId(transactionId)).thenReturn(null);

    BusinessException error=assertThrows(BusinessException.class,()->
        new RefundOperationsService(repository,permissions).requestLearnerRefund(actor,transactionId,"reason"));

    assertEquals("REFUND_NOT_ELIGIBLE",error.code());
    verify(repository,never()).createLearnerRequest(transactionId,learnerId,"reason");
  }

  @Test
  void missingTransactionReturnsNotFoundInsteadOfAnInfrastructureError() {
    UUID transactionId=UUID.randomUUID();
    var actor=new AuthenticatedActor(UUID.randomUUID(),null,"learner@example.test",UserRole.LEARNER,AccountStatus.ACTIVE);
    when(repository.transactionContext(transactionId))
        .thenThrow(new org.springframework.dao.EmptyResultDataAccessException(1));

    BusinessException error=assertThrows(BusinessException.class,()->
        new RefundOperationsService(repository,permissions).requestLearnerRefund(actor,transactionId,"reason"));

    assertEquals("PAYMENT_TRANSACTION_NOT_FOUND",error.code());
  }
}

package com.skillproof.backend.commerce.application;

import com.skillproof.backend.common.domain.BusinessException;
import com.skillproof.backend.commerce.infrastructure.RefundJdbcRepository;
import com.skillproof.backend.identity.domain.AuthenticatedActor;
import com.skillproof.backend.organization.application.PermissionService;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RefundOperationsService {
  private final RefundJdbcRepository repo; private final PermissionService permissions;
  public RefundOperationsService(RefundJdbcRepository repo,PermissionService permissions){this.repo=repo;this.permissions=permissions;}
  @Transactional public UUID requestFullRefund(AuthenticatedActor actor,UUID transaction,String reason){
    permissions.requireAdmin(actor);
    validateReason(reason);
    Map<String,Object> context=transactionContext(transaction);
    UUID existing=repo.activeRefundId(transaction);if(existing!=null)return existing;
    requireRefundable(context);
    long amount=((Number)context.get("amount_minor")).longValue();
    return createAdminApproved(transaction,amount,reason,actor.userId());
  }
  @Transactional public UUID requestAdminRefund(AuthenticatedActor actor,UUID transaction,long amount,String reason){
    permissions.requireAdmin(actor);validateReason(reason);
    Map<String,Object> context=transactionContext(transaction);requireRefundable(context);
    long total=((Number)context.get("amount_minor")).longValue();
    if(amount<1||amount>total)throw BusinessException.badRequest("INVALID_REFUND_AMOUNT","Refund amount must be positive and cannot exceed the order total");
    UUID existing=repo.activeRefundId(transaction);if(existing!=null)throw BusinessException.conflict("REFUND_ALREADY_OPEN","A refund request is already awaiting review or provider settlement");
    return createAdminApproved(transaction,amount,reason,actor.userId());
  }
  @Transactional public Map<String,Object> approve(AuthenticatedActor actor,UUID refundId,long amount,String decisionReason){
    permissions.requireAdmin(actor);validateDecisionReason(decisionReason);
    Map<String,Object> refund;
    try{refund=repo.reviewRefund(refundId);}catch(org.springframework.dao.EmptyResultDataAccessException e){throw BusinessException.notFound("REFUND_NOT_FOUND","Refund request was not found");}
    if(!"REQUESTED".equals(refund.get("status"))||!"PENDING".equals(refund.get("review_status")))throw BusinessException.conflict("REFUND_NOT_PENDING","Only a pending refund request can be approved");
    if(!"SUCCEEDED".equals(refund.get("transaction_status"))||!"ZALOPAY".equals(refund.get("provider"))||refund.get("provider_reference")==null)throw BusinessException.conflict("REFUND_NOT_ELIGIBLE","Only a succeeded ZaloPay payment with a known provider transaction can be refunded");
    if(amount<1)throw BusinessException.badRequest("INVALID_REFUND_AMOUNT","Refund amount must be positive");
    try{repo.approve(refundId,amount,actor.userId(),decisionReason.trim());}
    catch(DataAccessException e){throw BusinessException.conflict("REFUND_AMOUNT_EXCEEDS_REMAINDER","Refund exceeds the amount still refundable or this request was reviewed concurrently");}
    return repo.refundState(refundId);
  }
  @Transactional public Map<String,Object> reject(AuthenticatedActor actor,UUID refundId,String decisionReason){
    permissions.requireAdmin(actor);validateDecisionReason(decisionReason);
    try{repo.reject(refundId,actor.userId(),decisionReason.trim());}
    catch(org.springframework.dao.EmptyResultDataAccessException e){throw BusinessException.conflict("REFUND_NOT_PENDING","Only a pending refund request can be rejected");}
    return repo.refundState(refundId);
  }
  public List<Map<String,Object>> list(AuthenticatedActor actor){permissions.requireAdmin(actor);return repo.list();}
  @Transactional public Map<String,Object> requestLearnerRefund(AuthenticatedActor actor,UUID transaction,String reason){
    if(actor==null)throw BusinessException.unauthorized("AUTHENTICATION_REQUIRED","Sign in before requesting a refund");
    requireLearningAccount(actor);
    validateReason(reason);
    Map<String,Object> context=transactionContext(transaction);
    if(!actor.userId().equals(context.get("learner_id")))throw BusinessException.forbidden("PAYMENT_OWNER_REQUIRED","Payment transaction belongs to another learner");
    UUID existing=repo.activeRefundId(transaction);if(existing!=null)return repo.refundState(existing);
    requireRefundable(context);
    UUID created;
    try{created=repo.createLearnerRequest(transaction,actor.userId(),reason.trim());}
    catch(DataAccessException exception){UUID open=repo.activeRefundId(transaction);if(open!=null)return repo.refundState(open);throw BusinessException.conflict("REFUND_NOT_ELIGIBLE","Only the purchasing account may request a refund for a succeeded ZaloPay payment with a known provider transaction");}
    return repo.refundState(created);
  }
  public List<Map<String,Object>> myRefunds(AuthenticatedActor actor){
    if(actor==null)throw BusinessException.unauthorized("AUTHENTICATION_REQUIRED","Sign in before viewing refund history");
    requireLearningAccount(actor);
    return repo.listForLearner(actor.userId());
  }
  private UUID createAdminApproved(UUID transaction,long amount,String reason,UUID admin){
    try{return repo.createAdminApprovedRefund(transaction,amount,reason.trim(),admin);}
    catch(DataAccessException exception){UUID existing=repo.activeRefundId(transaction);if(existing!=null)return existing;throw BusinessException.conflict("REFUND_NOT_ELIGIBLE","Only a succeeded ZaloPay payment with a known provider transaction can be refunded once");}
  }
  private Map<String,Object> transactionContext(UUID transaction) {
    try {
      return repo.transactionContext(transaction);
    } catch (org.springframework.dao.EmptyResultDataAccessException exception) {
      throw BusinessException.notFound("PAYMENT_TRANSACTION_NOT_FOUND", "Payment transaction was not found");
    }
  }
  private void requireRefundable(Map<String,Object> context){
    if(!"SUCCEEDED".equals(context.get("transaction_status"))||!"ZALOPAY".equals(context.get("provider"))||context.get("provider_reference")==null)
      throw BusinessException.conflict("REFUND_NOT_ELIGIBLE","Only a succeeded ZaloPay payment with a known provider transaction can be refunded");
  }
  private void validateReason(String reason){if(reason==null||reason.isBlank()||reason.trim().length()>100)throw BusinessException.badRequest("INVALID_REFUND_REASON","Refund reason is required and limited to 100 characters");}
  private void validateDecisionReason(String reason){if(reason==null||reason.trim().length()<5||reason.trim().length()>1000)throw BusinessException.badRequest("INVALID_REFUND_DECISION_REASON","Refund decision reason must contain 5 to 1000 characters");}
  private void requireLearningAccount(AuthenticatedActor actor){if(actor.role()!=com.skillproof.backend.identity.domain.UserRole.LEARNER&&actor.role()!=com.skillproof.backend.identity.domain.UserRole.ORGANIZER)throw BusinessException.forbidden("LEARNER_CAPABILITY_REQUIRED","This account cannot use learner commerce features");}
}

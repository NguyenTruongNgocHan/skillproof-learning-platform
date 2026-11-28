package com.skillproof.backend.commerce.infrastructure;

import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class RefundJdbcRepository {
  private final JdbcTemplate db;
  public RefundJdbcRepository(JdbcTemplate db){this.db=db;}
  public UUID createLearnerRequest(UUID transaction,UUID learner,String reason){return db.queryForObject(
      "insert into payment_refund(payment_transaction_id,amount_minor,status,reason,review_status,requested_by_user_id) "
      + "select t.id,0,'REQUESTED',?,'PENDING',? from payment_transaction t join payment_order o on o.id=t.payment_order_id "
      + "where t.id=? and t.status='SUCCEEDED' and t.provider='ZALOPAY' and t.provider_reference is not null "
      + "and o.learner_id=? and not exists(select 1 from payment_refund r where r.payment_transaction_id=t.id and r.status='REQUESTED' and r.review_status in('PENDING','APPROVED')) returning id",
      UUID.class,reason,learner,transaction,learner);}
  public UUID createAdminApprovedRefund(UUID transaction,long amount,String reason,UUID admin){return db.queryForObject(
      "insert into payment_refund(payment_transaction_id,amount_minor,status,reason,review_status,reviewed_by_user_id,reviewed_at,review_reason) "
      + "select t.id,?,'REQUESTED',?,'APPROVED',?,now(),? from payment_transaction t "
      + "where t.id=? and t.status='SUCCEEDED' and t.provider='ZALOPAY' and t.provider_reference is not null "
      + "and not exists(select 1 from payment_refund r where r.payment_transaction_id=t.id and r.status='REQUESTED' and r.review_status in('PENDING','APPROVED')) returning id",
      UUID.class,amount,reason,admin,"Administrator initiated refund",transaction);}
  public Map<String,Object> transactionContext(UUID transaction){return db.queryForMap("select t.id,t.status transaction_status,t.provider,t.provider_reference,o.learner_id,o.amount_minor from payment_transaction t join payment_order o on o.id=t.payment_order_id where t.id=?",transaction);}
  public UUID activeRefundId(UUID transaction){return db.query("select id from payment_refund where payment_transaction_id=? and status='REQUESTED' and review_status in('PENDING','APPROVED') order by requested_at desc limit 1",(rs,n)->rs.getObject(1,UUID.class),transaction).stream().findFirst().orElse(null);}
  public Map<String,Object> refundState(UUID refund){return db.queryForMap("select id,payment_transaction_id,amount_minor,status,review_status,review_reason,submission_status,requested_at,reviewed_at,settled_at from payment_refund where id=?",refund);}
  public List<Map<String,Object>> listForLearner(UUID learner){return db.queryForList("select r.id,r.payment_transaction_id,r.amount_minor,r.status,r.review_status,r.review_reason,r.submission_status,r.reason,r.requested_at,r.reviewed_at,r.settled_at from payment_refund r join payment_transaction t on t.id=r.payment_transaction_id join payment_order o on o.id=t.payment_order_id where o.learner_id=? order by r.requested_at desc,r.id",learner);}
  public List<Map<String,Object>> list(){return db.queryForList("select r.id,r.payment_transaction_id,r.provider_refund_id,r.merchant_refund_id,r.amount_minor,r.status,r.review_status,r.requested_by_user_id,r.reviewed_by_user_id,r.review_reason,r.submission_status,r.reason,r.requested_at,r.reviewed_at,r.settled_at,r.last_error,r.attempts,t.provider,t.provider_reference,o.learner_id,o.amount_minor order_amount_minor from payment_refund r join payment_transaction t on t.id=r.payment_transaction_id join payment_order o on o.id=t.payment_order_id order by r.requested_at desc limit 500");}
  public Map<String,Object> reviewRefund(UUID id){return db.queryForMap("select r.id,r.payment_transaction_id,r.status,r.review_status,r.amount_minor,r.reason,t.provider,t.status transaction_status,t.provider_reference,o.amount_minor order_amount_minor from payment_refund r join payment_transaction t on t.id=r.payment_transaction_id join payment_order o on o.id=t.payment_order_id where r.id=? for update of r",id);}
  public UUID approve(UUID id,long amount,UUID admin,String reason){return db.queryForObject("update payment_refund set amount_minor=?,review_status='APPROVED',reviewed_by_user_id=?,reviewed_at=now(),review_reason=?,submission_status='PENDING',next_attempt_at=now(),last_error=null where id=? and status='REQUESTED' and review_status='PENDING' returning id",UUID.class,amount,admin,reason,id);}
  public UUID reject(UUID id,UUID admin,String reason){return db.queryForObject("update payment_refund set review_status='REJECTED',reviewed_by_user_id=?,reviewed_at=now(),review_reason=?,status='FAILED',last_error='Refund request rejected by administrator' where id=? and status='REQUESTED' and review_status='PENDING' returning id",UUID.class,admin,reason,id);}
  @Transactional public List<Map<String,Object>> claimDue(int max){return db.queryForList("with work as (select r.id,r.submission_status prior_submission_status from payment_refund r where r.status='REQUESTED' and r.review_status='APPROVED' and ((r.submission_status in('PENDING','FAILED') and r.next_attempt_at<=now()) or (r.submission_status='PROCESSING' and r.last_checked_at<=now()-interval '5 minutes') or (r.submission_status='SUBMITTED' and (r.last_checked_at is null or r.last_checked_at<=now()-interval '1 minute'))) order by r.next_attempt_at,r.requested_at for update skip locked limit ?) "
      + "update payment_refund r set submission_status=case when work.prior_submission_status='SUBMITTED' then 'SUBMITTED' else 'PROCESSING' end,attempts=r.attempts+1,last_checked_at=now(),next_attempt_at=now()+interval '5 minutes' from work where r.id=work.id "
      + "returning r.id,r.merchant_refund_id,r.submission_status,work.prior_submission_status,r.payment_transaction_id,r.amount_minor,r.reason",max);}
  public String ensureMerchantId(UUID id,int appId){String date=DateTimeFormatter.ofPattern("yyMMdd").withZone(ZoneId.of("Asia/Ho_Chi_Minh")).format(java.time.Instant.now());String candidate=date+"_"+appId+"_"+id.toString().replace("-","").substring(0,27);db.update("update payment_refund set merchant_refund_id=coalesce(merchant_refund_id,?) where id=?",candidate,id);return db.queryForObject("select merchant_refund_id from payment_refund where id=?",String.class,id);}
  public Map<String,Object> providerPayment(UUID transaction){return db.queryForMap("select t.provider_reference,t.payment_order_id,o.amount_minor from payment_transaction t join payment_order o on o.id=t.payment_order_id where t.id=?",transaction);}
  public void submitted(UUID id,String providerRefundId,String response){db.update("update payment_refund set submission_status='SUBMITTED',provider_refund_id=?,provider_response=?::jsonb,last_error=null,next_attempt_at=now()+interval '1 minute' where id=? and status='REQUESTED'",providerRefundId,response,id);}
  public void queryPending(UUID id,String response){db.update("update payment_refund set submission_status='SUBMITTED',provider_response=?::jsonb,last_error=null,next_attempt_at=now()+interval '1 minute' where id=? and status='REQUESTED'",response,id);}
  public void succeeded(UUID id,String response){db.update("update payment_refund set status='SUCCEEDED',submission_status='SUBMITTED',provider_response=?::jsonb,settled_at=now(),last_error=null where id=? and status='REQUESTED'",response,id);}
  public void failed(UUID id,String error,boolean terminal){db.update("update payment_refund set status=case when ? then 'FAILED' else 'REQUESTED' end,submission_status='FAILED',last_error=?,next_attempt_at=now()+interval '5 minutes' where id=? and status='REQUESTED'",terminal,error,id);}
}

package com.skillproof.backend.commerce.infrastructure;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.skillproof.backend.commerce.application.RefundGateway;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class RefundExecutionWorker {
  private final RefundJdbcRepository repo; private final RefundGateway gateway; private final ObjectMapper json; private final int appId;
  public RefundExecutionWorker(RefundJdbcRepository repo,RefundGateway gateway,ObjectMapper json,@Value("${skillproof.payment.zalopay.app-id:0}")int appId){this.repo=repo;this.gateway=gateway;this.json=json;this.appId=appId;}
  @Scheduled(fixedDelayString="${skillproof.payment.refund-poll-ms:30000}")
  public void execute(){
    List<Map<String,Object>> work=repo.claimDue(20);
    for(Map<String,Object> row:work){UUID id=(UUID)row.get("id");boolean query="SUBMITTED".equals(row.get("prior_submission_status"));
      try{
        String merchantId=repo.ensureMerchantId(id,appId);
        if(query){RefundGateway.RefundStatus status=gateway.query(merchantId);
          if(status==RefundGateway.RefundStatus.SUCCEEDED)repo.succeeded(id,"{\"query_status\":\"SUCCEEDED\"}");
          else if(status==RefundGateway.RefundStatus.FAILED)repo.failed(id,"Provider confirmed refund failure",true);
          else repo.queryPending(id,"{\"query_status\":\"PROCESSING\"}");
        }else{
          Map<String,Object> payment=repo.providerPayment((UUID)row.get("payment_transaction_id"));
          Object providerReference=payment.get("provider_reference");if(providerReference==null){repo.failed(id,"Missing ZaloPay transaction reference; reconciliation is required",true);continue;}String zpId=String.valueOf(providerReference);String reason=String.valueOf(row.get("reason"));
          Map<String,Object> response=gateway.submit(merchantId,zpId,((Number)row.get("amount_minor")).longValue(),reason);
          repo.submitted(id,response.get("refund_id")==null?null:String.valueOf(response.get("refund_id")),encode(response));
        }
      }catch(Exception error){String safe=error.getMessage()==null?"Refund provider request failed":error.getMessage();if(query){repo.queryPending(id,"{\"query_error\":\"provider temporarily unavailable\"}");}else{boolean terminal=error instanceof com.skillproof.backend.common.domain.BusinessException business&&"ZALOPAY_REFUND_REJECTED".equals(business.code());repo.failed(id,safe.substring(0,Math.min(500,safe.length())),terminal);}}
    }
  }
  private String encode(Object value){try{return json.writeValueAsString(value);}catch(Exception e){return "{}";}}
}

package com.skillproof.backend.commerce.api;

import com.skillproof.backend.commerce.application.RefundOperationsService;
import com.skillproof.backend.identity.domain.AuthenticatedActor;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController @RequestMapping("/api/v1/admin")
public class RefundAdminController {
  private final RefundOperationsService service;
  public RefundAdminController(RefundOperationsService service){this.service=service;}
  @PostMapping("/payment-transactions/{transactionId}/refunds") @ResponseStatus(HttpStatus.CREATED)
  public Map<String,Object> refund(@AuthenticationPrincipal AuthenticatedActor actor,@PathVariable UUID transactionId,@RequestBody Map<String,Object> body){
    String reason=String.valueOf(body.getOrDefault("reason",""));
    Object requested=body.get("amountMinor");
    UUID id=requested instanceof Number number
        ? service.requestAdminRefund(actor,transactionId,number.longValue(),reason)
        : service.requestFullRefund(actor,transactionId,reason);
    return Map.of("refundId",id);
  }
  @PostMapping("/payment-refunds/{refundId}/approve")
  public Map<String,Object> approve(@AuthenticationPrincipal AuthenticatedActor actor,@PathVariable UUID refundId,@RequestBody Map<String,Object> body){
    Object amount=body.get("amountMinor");
    if(!(amount instanceof Number number))throw com.skillproof.backend.common.domain.BusinessException.badRequest("REFUND_AMOUNT_REQUIRED","amountMinor is required when approving a refund");
    return service.approve(actor,refundId,number.longValue(),String.valueOf(body.getOrDefault("decisionReason","")));
  }
  @PostMapping("/payment-refunds/{refundId}/reject")
  public Map<String,Object> reject(@AuthenticationPrincipal AuthenticatedActor actor,@PathVariable UUID refundId,@RequestBody Map<String,Object> body){
    return service.reject(actor,refundId,String.valueOf(body.getOrDefault("decisionReason","")));
  }
  @GetMapping("/payment-refunds") public List<Map<String,Object>> refunds(@AuthenticationPrincipal AuthenticatedActor actor){return service.list(actor);}
}

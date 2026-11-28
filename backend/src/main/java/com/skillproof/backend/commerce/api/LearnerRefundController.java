package com.skillproof.backend.commerce.api;

import com.skillproof.backend.commerce.application.RefundOperationsService;
import com.skillproof.backend.identity.domain.AuthenticatedActor;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Learner-owned refund requests and refund-status history. */
@RestController
@RequestMapping("/api/v1/me")
public class LearnerRefundController {
  private final RefundOperationsService refunds;

  public LearnerRefundController(RefundOperationsService refunds) {
    this.refunds = refunds;
  }

  @PostMapping("/payment-transactions/{transactionId}/refunds")
  @ResponseStatus(HttpStatus.CREATED)
  public Map<String,Object> request(@AuthenticationPrincipal AuthenticatedActor actor,
      @PathVariable UUID transactionId,@RequestBody Map<String,Object> body) {
    return refunds.requestLearnerRefund(actor,transactionId,String.valueOf(body.getOrDefault("reason","")));
  }

  @GetMapping("/payment-refunds")
  public List<Map<String,Object>> mine(@AuthenticationPrincipal AuthenticatedActor actor) {
    return refunds.myRefunds(actor);
  }
}

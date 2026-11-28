package com.skillproof.backend.commerce.api;

import com.skillproof.backend.commerce.application.PaymentOrderService;
import com.skillproof.backend.identity.domain.AuthenticatedActor;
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
import org.springframework.web.bind.annotation.RequestParam;

@RestController
@RequestMapping("/api/v1")
public class PaymentOrderController {
  private final PaymentOrderService orders;
  public PaymentOrderController(PaymentOrderService orders) { this.orders = orders; }

  @PostMapping("/course-versions/{versionId}/payment-orders")
  @ResponseStatus(HttpStatus.CREATED)
  public Map<String, Object> course(@AuthenticationPrincipal AuthenticatedActor actor,
      @PathVariable UUID versionId, @RequestBody Map<String, Object> body) {
    return orders.createCourseOrder(actor, versionId, body);
  }
  @PostMapping("/course-versions/{versionId}/certificate-payment-orders")
  @ResponseStatus(HttpStatus.CREATED)
  public Map<String, Object> certificate(@AuthenticationPrincipal AuthenticatedActor actor,
      @PathVariable UUID versionId, @RequestBody Map<String, Object> body) {
    return orders.createCertificateOrder(actor, versionId, body);
  }
  @PostMapping("/community/content/{contentId}/payment-orders")
  @ResponseStatus(HttpStatus.CREATED)
  public Map<String, Object> community(@AuthenticationPrincipal AuthenticatedActor actor,
      @PathVariable UUID contentId, @RequestBody Map<String, Object> body) {
    return orders.createCommunityOrder(actor, contentId, body);
  }
  @GetMapping("/payment-orders/{orderId}")
  public Map<String, Object> get(@AuthenticationPrincipal AuthenticatedActor actor, @PathVariable UUID orderId) {
    return orders.get(actor, orderId);
  }

  @GetMapping("/me/payment-orders")
  public java.util.List<Map<String,Object>> history(@AuthenticationPrincipal AuthenticatedActor actor,
      @RequestParam(defaultValue="30") int limit,@RequestParam(defaultValue="0") int offset) {
    return orders.history(actor,limit,offset);
  }
}

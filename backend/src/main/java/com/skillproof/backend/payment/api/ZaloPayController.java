package com.skillproof.backend.payment.api;

import com.skillproof.backend.payment.api.model.PaymentOrderResponse;
import com.skillproof.backend.payment.application.PaymentOrderService;
import com.skillproof.backend.payment.application.ZaloPaySettlementService;
import com.skillproof.backend.payment.infrastructure.zalopay.ZaloPayClient;
import java.time.Instant;
import java.util.UUID;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import tools.jackson.databind.ObjectMapper;

@RestController
@RequestMapping("/api/v1/payments")
public class ZaloPayController {
  public record Callback(String data, String mac, int type) {}
  public record Acknowledgement(int return_code, String return_message) {}

  private final ZaloPayClient client;
  private final ZaloPaySettlementService settlement;
  private final PaymentOrderService orders;
  private final ObjectMapper json;

  public ZaloPayController(ZaloPayClient client, ZaloPaySettlementService settlement,
      PaymentOrderService orders, ObjectMapper json) {
    this.client = client;
    this.settlement = settlement;
    this.orders = orders;
    this.json = json;
  }

  @PostMapping("/zalopay/callback")
  public Acknowledgement callback(@RequestBody Callback input) {
    if (input == null || input.type() != 1 || !client.authentic(input.data(), input.mac())) {
      return new Acknowledgement(-1, "INVALID_SIGNATURE_OR_TYPE");
    }
    final tools.jackson.databind.JsonNode data;
    try {
      data = json.readTree(input.data());
    } catch (tools.jackson.core.JacksonException ex) {
      return new Acknowledgement(-1, "INVALID_PAYLOAD");
    }
    if (data.path("app_id").asInt() != client.appId()) {
      return new Acknowledgement(-1, "INVALID_APP_ID");
    }
    var result = settlement.settle(data.path("app_trans_id").asText(),
        data.path("amount").asLong(), data.path("zp_trans_id").asText(),
        Instant.ofEpochMilli(data.path("server_time").asLong()));
    return new Acknowledgement(result == ZaloPaySettlementService.Result.ACCEPTED ? 1 : -1,
        result.name());
  }

  @PostMapping("/orders/{id}/reconcile")
  public PaymentOrderResponse reconcile(Authentication auth, @PathVariable UUID id) {
    UUID learner = (UUID) auth.getPrincipal();
    var order = orders.detail(learner, id);
    if (client.configured() && "ZALOPAY".equals(order.getProvider())
        && ("PENDING".equals(order.getStatus()) || "EXPIRED".equals(order.getStatus()))) {
      var result = client.query(order.getProviderReference());
      if (result.path("return_code").asInt() == 1) {
        settlement.settle(order.getProviderReference(), result.path("amount").asLong(),
            result.path("zp_trans_id").asText(),
            Instant.ofEpochMilli(result.path("server_time").asLong()));
      }
    }
    return PaymentOrderResponse.from(orders.detail(learner, id));
  }
}

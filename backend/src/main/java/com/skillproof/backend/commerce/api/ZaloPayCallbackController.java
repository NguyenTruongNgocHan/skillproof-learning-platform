package com.skillproof.backend.commerce.api;

import com.skillproof.backend.commerce.application.PaymentCallbackService;
import java.util.Map;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/commerce/zalopay")
public class ZaloPayCallbackController {
  private final PaymentCallbackService callbacks;
  public ZaloPayCallbackController(PaymentCallbackService callbacks) { this.callbacks = callbacks; }

  @PostMapping("/callback")
  public Map<String, Object> callback(@RequestBody String raw,
      @RequestHeader(value = "X-ZaloPay-Mac", required = false) String signature) {
    callbacks.settleZaloPayCallback(raw, signature);
    return Map.of("return_code", 1, "return_message", "success");
  }
}

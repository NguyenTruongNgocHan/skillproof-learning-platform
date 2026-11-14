package com.skillproof.backend.payment.infrastructure.zalopay;

import com.skillproof.backend.common.exception.ConflictException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Component
public class ZaloPayClient {
  private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(4)).build();
  private final ObjectMapper json;
  private final int appId;
  private final String key1;
  private final String key2;
  private final String callback;
  private final String redirect;
  private final String base;
  private final boolean enabled;

  public ZaloPayClient(ObjectMapper json,
      @Value("${skillproof.payment.provider:VNPAY}") String provider,
      @Value("${skillproof.payment.zalopay.app-id:0}") int appId,
      @Value("${skillproof.payment.zalopay.key1:}") String key1,
      @Value("${skillproof.payment.zalopay.key2:}") String key2,
      @Value("${skillproof.payment.zalopay.callback-url:}") String callback,
      @Value("${skillproof.payment.zalopay.redirect-url:}") String redirect,
      @Value("${skillproof.payment.zalopay.base-url:https://sb-openapi.zalopay.vn/v2}") String base) {
    this.json = json;
    this.appId = appId;
    this.key1 = key1;
    this.key2 = key2;
    this.callback = callback;
    this.redirect = redirect;
    this.base = base;
    if (!provider.equals("ZALOPAY") && !provider.equals("VNPAY")) {
      throw new IllegalArgumentException("Unsupported payment provider");
    }
    enabled = provider.equals("ZALOPAY");
    if (enabled && (!configured() || !https(callback) || redirect.isBlank() || !https(base))) {
      throw new IllegalArgumentException("Incomplete ZaloPay configuration");
    }
  }

  private static boolean https(String value) {
    var uri = URI.create(value);
    return "https".equals(uri.getScheme()) && uri.getHost() != null;
  }

  public boolean enabled() { return enabled; }

  public boolean configured() { return appId > 0 && !key1.isBlank() && !key2.isBlank(); }

  public int appId() { return appId; }

  public static String reference(UUID id, Instant created) {
    return DateTimeFormatter.ofPattern("yyMMdd").withZone(ZoneId.of("Asia/Ho_Chi_Minh"))
        .format(created) + "_" + id.toString().replace("-", "");
  }

  public String create(String ref, UUID learner, long amount, Instant now) {
    String item = "[]";
    String embed = json.writeValueAsString(Map.of("redirecturl", redirect));
    long time = now.toEpochMilli();
    String signed = String.join("|", Integer.toString(appId), ref, learner.toString(),
        Long.toString(amount), Long.toString(time), embed, item);
    var request = new LinkedHashMap<String, Object>();
    request.put("app_id", appId);
    request.put("app_trans_id", ref);
    request.put("app_user", learner.toString());
    request.put("app_time", time);
    request.put("amount", amount);
    request.put("item", item);
    request.put("embed_data", embed);
    request.put("description", "SkillProof " + ref);
    request.put("callback_url", callback);
    request.put("expire_duration_seconds", 900);
    request.put("mac", mac(key1, signed));
    JsonNode result = post("/create", request);
    String url = result.path("order_url").asText("");
    if (result.path("return_code").asInt() != 1 || url.isBlank() || !https(url)) {
      throw new ConflictException("ZALOPAY_ORDER_REJECTED", "Sandbox did not provide a checkout URL");
    }
    return url;
  }

  public JsonNode query(String ref) {
    return post("/query", Map.of("app_id", appId, "app_trans_id", ref,
        "mac", mac(key1, appId + "|" + ref + "|" + key1)));
  }

  public boolean authentic(String data, String signature) {
    if (!configured() || data == null || data.length() > 32000 || signature == null
        || !signature.matches("[0-9a-fA-F]{64}")) return false;
    return MessageDigest.isEqual(HexFormat.of().parseHex(mac(key2, data)),
        HexFormat.of().parseHex(signature));
  }

  private JsonNode post(String path, Map<String, ?> payload) {
    try {
      var request = HttpRequest.newBuilder(URI.create(base + path)).timeout(Duration.ofSeconds(8))
          .header("Content-Type", "application/json")
          .POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(payload))).build();
      var response = http.send(request, HttpResponse.BodyHandlers.ofString());
      if (response.statusCode() >= 200 && response.statusCode() < 300) {
        return json.readTree(response.body());
      }
    } catch (InterruptedException ex) {
      Thread.currentThread().interrupt();
    } catch (java.io.IOException ex) {
      // Network error.
    } catch (tools.jackson.core.JacksonException ex) {
      // Report a stable application error without recording credentials or provider payload.
    }
    throw new ConflictException("ZALOPAY_UNAVAILABLE", "Payment provider did not respond");
  }

  private static String mac(String key, String data) {
    try {
      Mac mac = Mac.getInstance("HmacSHA256");
      mac.init(new SecretKeySpec(key.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
      return HexFormat.of().formatHex(mac.doFinal(data.getBytes(StandardCharsets.UTF_8)));
    } catch (java.security.GeneralSecurityException ex) {
      throw new IllegalStateException("Cannot sign payment data", ex);
    }
  }
}

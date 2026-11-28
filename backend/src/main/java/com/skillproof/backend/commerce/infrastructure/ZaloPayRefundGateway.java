package com.skillproof.backend.commerce.infrastructure;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.skillproof.backend.common.domain.BusinessException;
import com.skillproof.backend.commerce.application.RefundGateway;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.HexFormat;
import java.util.Map;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class ZaloPayRefundGateway implements RefundGateway {
  private final ObjectMapper json; private final int appId; private final String key1,key2,baseUrl;
  private final HttpClient http=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
  public ZaloPayRefundGateway(ObjectMapper json,@Value("${skillproof.payment.zalopay.app-id:0}") int appId,
      @Value("${skillproof.payment.zalopay.key1:}") String key1,@Value("${skillproof.payment.zalopay.key2:}") String key2,
      @Value("${skillproof.payment.zalopay.base-url:https://sb-openapi.zalopay.vn/v2}") String baseUrl){this.json=json;this.appId=appId;this.key1=key1;this.key2=key2;this.baseUrl=baseUrl;}

  @Override public Map<String,Object> submit(String merchantRefundId,String zpTransId,long amount,String description){
    Map<String,Object> body=new LinkedHashMap<>();long timestamp=System.currentTimeMillis();
    body.put("app_id",appId);body.put("m_refund_id",merchantRefundId);body.put("zp_trans_id",zpTransId);body.put("amount",amount);body.put("timestamp",timestamp);body.put("description",description);
    body.put("mac",hmac(key2,appId+"|"+zpTransId+"|"+amount+"|"+description+"|"+timestamp));
    Map<String,Object> response=post("/refund",body);
    if(number(response.get("return_code"))!=1&&number(response.get("return_code"))!=3)throw BusinessException.conflict("ZALOPAY_REFUND_REJECTED","ZaloPay did not accept the refund request");
    return response;
  }
  @Override public RefundStatus query(String merchantRefundId){
    long timestamp=System.currentTimeMillis();Map<String,Object> body=new LinkedHashMap<>();body.put("app_id",appId);body.put("m_refund_id",merchantRefundId);body.put("timestamp",timestamp);
    body.put("mac",hmac(key1,appId+"|"+merchantRefundId+"|"+timestamp));Map<String,Object> response=post("/query_refund",body);
    if(number(response.get("return_code"))!=1)throw BusinessException.conflict("ZALOPAY_REFUND_QUERY_REJECTED","ZaloPay could not process the refund status query");
    return switch(number(response.get("refund_status"))){case 1->RefundStatus.SUCCEEDED;case 2->RefundStatus.FAILED;case 3->RefundStatus.PROCESSING;default->throw BusinessException.conflict("ZALOPAY_REFUND_QUERY_REJECTED","ZaloPay returned an unknown refund status");};
  }
  private Map<String,Object> post(String path,Map<String,Object> payload){
    if(appId<=0||key2.isBlank()||(path.equals("/query_refund")&&key1.isBlank()))throw BusinessException.conflict("ZALOPAY_REFUND_NOT_CONFIGURED","ZaloPay refund credentials are not configured");
    try{String body=json.writeValueAsString(payload);HttpResponse<String> response=http.send(HttpRequest.newBuilder(URI.create(baseUrl+path)).timeout(Duration.ofSeconds(12)).header("Content-Type","application/json").POST(HttpRequest.BodyPublishers.ofString(body)).build(),HttpResponse.BodyHandlers.ofString());if(response.statusCode()<200||response.statusCode()>=300)throw BusinessException.conflict("ZALOPAY_REFUND_UNAVAILABLE","ZaloPay refund service is unavailable");Map<?,?> raw=json.readValue(response.body(),Map.class);Map<String,Object> result=new LinkedHashMap<>();raw.forEach((k,v)->result.put(String.valueOf(k),v));return result;}
    catch(BusinessException e){throw e;}catch(InterruptedException e){Thread.currentThread().interrupt();throw BusinessException.conflict("ZALOPAY_REFUND_UNAVAILABLE","ZaloPay refund request was interrupted");}catch(Exception e){throw BusinessException.conflict("ZALOPAY_REFUND_UNAVAILABLE","ZaloPay refund request failed");}
  }
  private int number(Object value){return value instanceof Number n?n.intValue():Integer.MIN_VALUE;}
  private String hmac(String key,String input){try{Mac m=Mac.getInstance("HmacSHA256");m.init(new SecretKeySpec(key.getBytes(StandardCharsets.UTF_8),"HmacSHA256"));return HexFormat.of().formatHex(m.doFinal(input.getBytes(StandardCharsets.UTF_8)));}catch(Exception e){throw new IllegalStateException(e);}}
}

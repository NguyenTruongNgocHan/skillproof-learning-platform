package com.skillproof.backend.commerce.application;
import java.util.Map;import java.util.UUID;
public interface PaymentGateway { Checkout create(UUID orderId,UUID learnerId,long amountMinor,String currency); boolean verifyCallback(String rawPayload,String signature); record Checkout(String provider,String providerTransactionId,String checkoutUrl,Map<String,Object> request,Map<String,Object> response){} }

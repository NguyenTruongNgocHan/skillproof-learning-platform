package com.skillproof.backend.identity.infrastructure.oauth;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.skillproof.backend.common.domain.BusinessException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class GoogleIdentityProvider {
  private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
  private final ObjectMapper json;
  private final String clientId;

  public GoogleIdentityProvider(ObjectMapper json,
      @Value("${skillproof.oauth.google-client-id:}") String clientId) {
    this.json = json;
    this.clientId = clientId;
  }

  public GoogleProfile verify(String idToken) {
    if (clientId.isBlank()) {
      throw BusinessException.conflict("OAUTH_PROVIDER_NOT_CONFIGURED", "Google OAuth is not configured");
    }
    if (idToken == null || idToken.isBlank() || idToken.length() > 8192) {
      throw BusinessException.badRequest("INVALID_OAUTH_TOKEN", "A valid Google ID token is required");
    }
    try {
      String encoded = URLEncoder.encode(idToken, StandardCharsets.UTF_8);
      HttpRequest request = HttpRequest.newBuilder()
          .uri(URI.create("https://oauth2.googleapis.com/tokeninfo?id_token=" + encoded))
          .timeout(Duration.ofSeconds(8)).GET().build();
      HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
      if (response.statusCode() != 200) {
        throw BusinessException.unauthorized("OAUTH_TOKEN_INVALID", "Google ID token could not be verified");
      }
      var claims = json.readTree(response.body());
      String issuer = claims.path("iss").asText();
      String audience = claims.path("aud").asText();
      long expiresAt = claims.path("exp").asLong(0);
      boolean emailVerified = claims.path("email_verified").asBoolean(false);
      String subject = claims.path("sub").asText();
      String email = claims.path("email").asText();
      String name = claims.path("name").asText(email);
      if (!email.contains("@") || !("accounts.google.com".equals(issuer) || "https://accounts.google.com".equals(issuer))
          || !clientId.equals(audience) || expiresAt <= Instant.now().getEpochSecond()
          || !emailVerified || subject.isBlank() || email.isBlank()) {
        throw BusinessException.unauthorized("OAUTH_TOKEN_INVALID", "Google ID token claims are invalid");
      }
      return new GoogleProfile(subject, email, name);
    } catch (BusinessException ex) {
      throw ex;
    } catch (InterruptedException ex) {
      Thread.currentThread().interrupt();
      throw BusinessException.conflict("OAUTH_PROVIDER_UNAVAILABLE", "Google identity verification was interrupted");
    } catch (Exception ex) {
      throw BusinessException.conflict("OAUTH_PROVIDER_UNAVAILABLE", "Google identity verification failed");
    }
  }

  public record GoogleProfile(String subject, String email, String displayName) {}
}

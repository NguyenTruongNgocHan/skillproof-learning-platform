package com.skillproof.backend.identity.api;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.UUID;

public final class AuthDtos {
  private AuthDtos() {}
  public record RegisterRequest(
      @Email @NotBlank @Size(max = 320) String email,
      @NotBlank @Size(min = 10, max = 128) String password,
      @NotBlank @Size(min = 2, max = 100) String displayName) {}
  public record LoginRequest(@Email @NotBlank String email, @NotBlank String password) {}
  public record OAuthLoginRequest(@NotBlank @Size(max = 8192) String idToken) {}
  public record RefreshRequest(@NotBlank String refreshToken) {}
  public record VerifyEmailRequest(@NotBlank String token) {}
  public record ForgotPasswordRequest(@Email @NotBlank String email) {}
  public record ResetPasswordRequest(
      @NotBlank String token, @NotBlank @Size(min = 10, max = 128) String newPassword) {}
  public record AuthResponse(
      String accessToken, String refreshToken, String tokenType, Instant accessExpiresAt,
      UUID userId, String role, String status) {}
  public record MessageResponse(String message) {}
}

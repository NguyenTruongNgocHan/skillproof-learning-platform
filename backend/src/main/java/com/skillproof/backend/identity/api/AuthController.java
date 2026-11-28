package com.skillproof.backend.identity.api;

import com.skillproof.backend.identity.application.AuthService;
import com.skillproof.backend.identity.domain.AuthenticatedActor;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {
  private final AuthService service;
  public AuthController(AuthService service) { this.service = service; }

  @PostMapping("/register")
  @ResponseStatus(HttpStatus.CREATED)
  public AuthDtos.AuthResponse register(
      @Valid @RequestBody AuthDtos.RegisterRequest request, HttpServletRequest http) {
    return service.register(request, http.getHeader("User-Agent"), http.getRemoteAddr());
  }

  @PostMapping("/login")
  public AuthDtos.AuthResponse login(
      @Valid @RequestBody AuthDtos.LoginRequest request, HttpServletRequest http) {
    return service.login(request, http.getHeader("User-Agent"), http.getRemoteAddr());
  }

  @PostMapping("/oauth/google")
  public AuthDtos.AuthResponse google(@Valid @RequestBody AuthDtos.OAuthLoginRequest request,
      HttpServletRequest http) {
    return service.loginGoogle(request.idToken(), http.getHeader("User-Agent"), http.getRemoteAddr());
  }

  @PostMapping("/refresh")
  public AuthDtos.AuthResponse refresh(@Valid @RequestBody AuthDtos.RefreshRequest request) {
    return service.refresh(request.refreshToken());
  }

  @PostMapping("/logout")
  public AuthDtos.MessageResponse logout(@AuthenticationPrincipal AuthenticatedActor actor) {
    service.logout(actor);
    return new AuthDtos.MessageResponse("Signed out");
  }

  @PostMapping("/verify-email")
  public AuthDtos.MessageResponse verify(@Valid @RequestBody AuthDtos.VerifyEmailRequest request) {
    service.verify(request.token());
    return new AuthDtos.MessageResponse("Email verified");
  }

  @PostMapping("/forgot-password")
  public AuthDtos.MessageResponse forgot(@Valid @RequestBody AuthDtos.ForgotPasswordRequest request) {
    service.requestPasswordReset(request.email());
    return new AuthDtos.MessageResponse("If the account exists, password reset instructions will be sent");
  }

  @PostMapping("/reset-password")
  public AuthDtos.MessageResponse reset(@Valid @RequestBody AuthDtos.ResetPasswordRequest request) {
    service.resetPassword(request.token(), request.newPassword());
    return new AuthDtos.MessageResponse("Password changed; existing sessions were revoked");
  }
}

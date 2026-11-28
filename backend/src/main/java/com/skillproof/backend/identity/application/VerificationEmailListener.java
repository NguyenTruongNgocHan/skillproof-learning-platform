package com.skillproof.backend.identity.application;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
public class VerificationEmailListener {
  private static final Logger log = LoggerFactory.getLogger(VerificationEmailListener.class);
  private final JavaMailSender mail;
  private final String from;
  private final String frontendUrl;

  public VerificationEmailListener(JavaMailSender mail,
      @Value("${app.mail.from:noreply@skillproof.local}") String from,
      @Value("${app.frontend-url:http://localhost:5173}") String frontendUrl) {
    this.mail = mail; this.from = from; this.frontendUrl = frontendUrl;
  }

  @TransactionalEventListener
  public void sendVerification(AuthService.VerificationRequested event) {
    deliver(event.userId(), event.email(), "Verify your SkillProof account", "/verify-email", event.rawToken());
  }

  @TransactionalEventListener
  public void sendReset(AuthService.PasswordResetRequested event) {
    deliver(event.userId(), event.email(), "Reset your SkillProof password", "/reset-password", event.rawToken());
  }

  private void deliver(java.util.UUID userId, String email, String subject, String route, String token) {
    try {
      var message = new SimpleMailMessage(); message.setFrom(from); message.setTo(email);
      message.setSubject(subject); message.setText("Open this link: " + frontendUrl + route + "?token=" + token);
      mail.send(message);
    } catch (RuntimeException ex) { log.warn("Could not deliver account email to account {}", userId); }
  }
}

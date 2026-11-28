package com.skillproof.backend.organization.application;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

/** Sends organization invitations only after their token hash has committed. */
@Component
public class OrganizationInvitationEmailListener {
  private static final Logger log = LoggerFactory.getLogger(OrganizationInvitationEmailListener.class);
  private final JavaMailSender mail;
  private final String from;
  private final String frontendUrl;

  public OrganizationInvitationEmailListener(JavaMailSender mail,
      @Value("${app.mail.from:noreply@skillproof.local}") String from,
      @Value("${app.frontend-url:http://localhost:5173}") String frontendUrl) {
    this.mail = mail;
    this.from = from;
    this.frontendUrl = frontendUrl;
  }

  @TransactionalEventListener
  public void send(OrganizationMembershipService.OrganizationInvitationRequested event) {
    try {
      SimpleMailMessage message = new SimpleMailMessage();
      message.setFrom(from);
      message.setTo(event.email());
      message.setSubject("You are invited to join an organization on SkillProof");
      message.setText("Review and accept the invitation after signing in: " + frontendUrl
          + "/organizer/invitations/" + event.token() + "/accept");
      mail.send(message);
    } catch (RuntimeException ex) {
      log.warn("Could not deliver organization invitation {}", event.invitationId());
    }
  }
}

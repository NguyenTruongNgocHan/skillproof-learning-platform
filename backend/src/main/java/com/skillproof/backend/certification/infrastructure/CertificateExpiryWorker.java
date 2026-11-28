package com.skillproof.backend.certification.infrastructure;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Persists certificate expiry after its configured validity window elapses. */
@Component
public class CertificateExpiryWorker {
  private final JdbcTemplate jdbc;

  public CertificateExpiryWorker(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  @Scheduled(fixedDelayString = "${skillproof.certificate.expiry-poll-ms:3600000}")
  @Transactional
  public int expireCertificates() {
    return jdbc.update("update certificate set status='EXPIRED' where status='ISSUED' and expires_at is not null and expires_at<=now()");
  }
}

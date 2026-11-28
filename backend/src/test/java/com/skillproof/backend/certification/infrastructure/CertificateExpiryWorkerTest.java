package com.skillproof.backend.certification.infrastructure;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

class CertificateExpiryWorkerTest {
  @Test
  void marksOnlyIssuedCertificatesWhoseValidityHasElapsed() {
    JdbcTemplate jdbc = mock(JdbcTemplate.class);
    when(jdbc.update("update certificate set status='EXPIRED' where status='ISSUED' and expires_at is not null and expires_at<=now()"))
        .thenReturn(3);

    int expired = new CertificateExpiryWorker(jdbc).expireCertificates();

    assertEquals(3, expired);
    verify(jdbc).update("update certificate set status='EXPIRED' where status='ISSUED' and expires_at is not null and expires_at<=now()");
  }
}

package com.skillproof.backend.certification.infrastructure;

import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/** Publicly safe certificate facts backed by the canonical certificate and chain proof rows. */
@Repository
public class PublicCertificateJdbcRepository {
  private final JdbcTemplate jdbc;

  public PublicCertificateJdbcRepository(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  public Map<String,Object> findByCredentialId(String credentialId) {
    return jdbc.queryForMap("""
        select c.credential_id,c.credential_hash,c.status certificate_status,c.issued_at,c.expires_at,c.revoked_at,
               v.title course_title,v.version_no course_version_no,org.display_name organization_name,
               cp.status program_status,cp.credential_template,
               p.chain_id,p.contract_address,p.token_id,p.metadata_uri,p.anchored_at,
               coalesce((select o.status from certificate_chain_operation o
                         where o.certificate_id=c.id and o.operation_type='ISSUE'
                         order by o.created_at desc limit 1),'NOT_ISSUED') issue_operation_status
        from certificate c
        join certification_program cp on cp.id=c.certification_program_id
        join course_version v on v.id=cp.course_version_id
        join organization o on o.id=cp.organization_id
        join organization_revision org on org.id=o.current_revision_id
        left join certificate_provenance p on p.certificate_id=c.id
        where c.credential_id=?
        """, credentialId);
  }
}

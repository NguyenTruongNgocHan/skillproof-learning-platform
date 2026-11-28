package com.skillproof.backend.organization.infrastructure;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class OrganizationGovernanceJdbcRepository {
  private final JdbcTemplate jdbc;

  public OrganizationGovernanceJdbcRepository(JdbcTemplate jdbc) { this.jdbc = jdbc; }

  public List<Map<String, Object>> list() {
    return jdbc.queryForList("""
        select o.id organization_id, o.status, o.created_at, o.updated_at,
               u.id owner_user_id, u.display_name owner_name, u.email owner_email,
               r.display_name, r.legal_name, r.country_code, r.industry,
               (select count(*) from organization_membership m where m.organization_id=o.id and m.status='ACTIVE') active_members
        from organization o join user_account u on u.id=o.owner_user_id
        left join organization_revision r on r.id=o.current_revision_id
        order by o.updated_at desc, o.id
        """);
  }

  public int changeStatus(UUID organizationId, UUID adminId, boolean suspend, String reason) {
    String from = suspend ? "APPROVED" : "SUSPENDED";
    String to = suspend ? "SUSPENDED" : "APPROVED";
    int changed = jdbc.update("update organization set status=?,updated_at=now() where id=? and status=?", to, organizationId, from);
    if (changed == 1) {
      jdbc.update("insert into security_audit_event(user_account_id,event_type,outcome,subject,details) "
          + "values(?,?, 'SUCCESS', ?, jsonb_build_object('reason',?))",
          adminId, suspend ? "ORGANIZATION_SUSPENDED" : "ORGANIZATION_RESTORED", organizationId.toString(), reason);
    }
    return changed;
  }
}

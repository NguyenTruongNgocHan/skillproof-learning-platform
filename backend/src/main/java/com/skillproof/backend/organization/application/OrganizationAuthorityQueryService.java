package com.skillproof.backend.organization.application;

import com.skillproof.backend.identity.contract.IdentityAccessQuery;
import com.skillproof.backend.organization.contract.OrganizationAuthorityQuery;
import com.skillproof.backend.organization.infrastructure.OrganizationRepository;
import java.util.UUID;
import org.springframework.stereotype.Service;

@Service
public class OrganizationAuthorityQueryService implements OrganizationAuthorityQuery {

  @org.springframework.beans.factory.annotation.Autowired
  private com.skillproof.backend.organization.contract.ScopedAuthorityQuery scoped;

  private final OrganizationRepository organizations;
  private final IdentityAccessQuery identities;

  public OrganizationAuthorityQueryService(
      OrganizationRepository organizations, IdentityAccessQuery identities) {
    this.organizations = organizations;
    this.identities = identities;
  }

  @Override
  public boolean activeMember(UUID org, UUID actor) {
    return organizations.activeMember(org, actor);
  }

  @Override
  public boolean hasAuthority(UUID organizationId, UUID actorId, String authority) {
    String action =
        switch (authority) {
          case "MANAGE_CONTENT" -> "COURSE_EDIT";
          case "MANAGE_PRICING" -> "PRICING_MANAGE";
          case "ISSUE_CERTIFICATES" -> "CERTIFICATE_ISSUE";
          case "GRADE_ASSIGNMENTS" -> "ASSIGNMENT_GRADE";
          case "VIEW_ANALYTICS" -> "VIEW_ANALYTICS";
          default -> null;
        };
    if (action != null && scoped != null)
      return scoped.allowed(actorId, organizationId, action, "ORGANIZATION", null);
    return identities.isActiveOrganizer(actorId)
        && organizations.hasGrant(organizationId, actorId, authority);
  }
}

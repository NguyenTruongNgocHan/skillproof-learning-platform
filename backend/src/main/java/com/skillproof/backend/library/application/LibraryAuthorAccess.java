package com.skillproof.backend.library.application;

import com.skillproof.backend.identity.contract.IdentityAccessQuery;
import com.skillproof.backend.library.infrastructure.persistence.LibraryResourceEntity;
import com.skillproof.backend.organization.contract.OrganizationAuthorityQuery;
import java.util.UUID;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;

@Component
public class LibraryAuthorAccess {

  @org.springframework.beans.factory.annotation.Autowired
  private com.skillproof.backend.organization.contract.ScopedAuthorityQuery scoped;

  private final IdentityAccessQuery identities;
  private final OrganizationAuthorityQuery organizations;

  public LibraryAuthorAccess(
      IdentityAccessQuery identities, OrganizationAuthorityQuery organizations) {
    this.identities = identities;
    this.organizations = organizations;
  }

  public void organization(UUID actor, UUID organization) {
    if (!(scoped != null
        ? scoped.allowed(actor, organization, "LIBRARY_EDIT", "ORGANIZATION", null)
        : organizations.hasAuthority(organization, actor, "MANAGE_CONTENT"))) {
      throw new AccessDeniedException("Approved organization content authority required");
    }
  }

  public void manage(UUID actor, LibraryResourceEntity resource) {
    if (resource.getOrganizationId() != null) {
      if (scoped == null) organization(actor, resource.getOrganizationId());
      else
        scoped.require(
            actor, resource.getOrganizationId(), "LIBRARY_EDIT", "LIBRARY", resource.getId());
    } else if (!identities.isActiveLearner(actor) || !actor.equals(resource.getAuthorId())) {
      throw new AccessDeniedException("Resource author required");
    }
  }

  public void publish(UUID actor, LibraryResourceEntity resource) {
    if (resource.getOrganizationId() == null) {
      manage(actor, resource);
      return;
    }
    scoped.require(
        actor, resource.getOrganizationId(), "LIBRARY_PUBLISH", "LIBRARY", resource.getId());
  }

  public void pricing(UUID actor, LibraryResourceEntity resource) {
    if (resource.getOrganizationId() == null) {
      manage(actor, resource);
      return;
    }
    scoped.require(
        actor, resource.getOrganizationId(), "PRICING_MANAGE", "LIBRARY", resource.getId());
  }

  public boolean canRead(UUID actor, LibraryResourceEntity resource) {
    if (identities.isActiveAdmin(actor)) {
      return true;
    }
    try {
      manage(actor, resource);
      return true;
    } catch (AccessDeniedException denied) {
      return false;
    }
  }
}

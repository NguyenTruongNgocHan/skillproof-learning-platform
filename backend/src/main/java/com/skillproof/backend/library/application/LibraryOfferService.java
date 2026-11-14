package com.skillproof.backend.library.application;

import com.skillproof.backend.commerce.contract.ProductOfferQuery;
import com.skillproof.backend.commerce.domain.ProductType;
import com.skillproof.backend.common.exception.NotFoundException;
import com.skillproof.backend.library.infrastructure.persistence.LibraryResourceRepository;
import java.util.UUID;
import org.springframework.stereotype.Service;

@Service
public class LibraryOfferService
    implements com.skillproof.backend.library.contract.LibraryOfferQuery {

  private final com.skillproof.backend.organization.contract.OrganizationPublicQuery organizations;
  private final LibraryResourceRepository resources;

  public LibraryOfferService(
      LibraryResourceRepository resources,
      com.skillproof.backend.organization.contract.OrganizationPublicQuery organizations) {
    this.resources = resources;
    this.organizations = organizations;
  }

  public ProductOfferQuery.Offer offer(UUID id) {
    var r =
        resources
            .findById(id)
            .orElseThrow(
                () -> new NotFoundException("LIBRARY_RESOURCE_NOT_FOUND", "Resource not found"));
    var org =
        r.getOrganizationId() == null
            ? java.util.Optional
                .<com.skillproof.backend.organization.contract.OrganizationPublicQuery
                        .OrganizationView>
                    empty()
            : organizations.find(r.getOrganizationId());
    boolean approved = r.getOrganizationId() == null || org.map(o -> o.approved()).orElse(false);
    boolean serving =
        r.getOrganizationId() == null
            || org.map(o -> !"SUSPENDED".equals(o.status())).orElse(false);
    return new ProductOfferQuery.Offer(
        ProductType.RESOURCE,
        id,
        r.getOrganizationId(),
        r.getTitle(),
        r.getPriceVnd(),
        "PUBLIC".equals(r.getAccessMode()) && approved,
        "PUBLISHED".equals(r.getStatus()) && serving);
  }
}

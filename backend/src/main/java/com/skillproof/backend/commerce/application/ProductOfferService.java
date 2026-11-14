package com.skillproof.backend.commerce.application;

import com.skillproof.backend.commerce.contract.ProductOfferQuery;
import com.skillproof.backend.commerce.domain.ProductType;
import com.skillproof.backend.course.contract.CourseOfferQuery;
import com.skillproof.backend.library.contract.LibraryOfferQuery;
import java.util.UUID;
import org.springframework.stereotype.Service;

@Service
public class ProductOfferService implements ProductOfferQuery {

  @org.springframework.beans.factory.annotation.Autowired
  private com.skillproof.backend.community.contract.CommunityOfferQuery community;

  private final CourseOfferQuery courses;
  private final LibraryOfferQuery resources;

  public ProductOfferService(CourseOfferQuery courses, LibraryOfferQuery resources) {
    this.courses = courses;
    this.resources = resources;
  }

  @org.springframework.beans.factory.annotation.Autowired
  private org.springframework.beans.factory.ObjectProvider<
          com.skillproof.backend.access.contract.AccessPolicyQuery>
      policies;

  @Override
  public Offer offer(ProductType type, UUID id) {
    Offer o =
        type == ProductType.COMMUNITY
            ? community.offer(id)
            : type == ProductType.RESOURCE ? resources.offer(id) : courses.offer(type, id);
    if (type == ProductType.CERTIFICATION)
      return new Offer(type, id, o.organizationId(), o.title(), 0, false, o.available());
    String mode = policies == null ? null : policies.getObject().mode(type.name(), id);
    return new Offer(
        o.type(),
        o.productId(),
        o.organizationId(),
        o.title(),
        o.priceVnd(),
        o.purchasable() && !"INVITE_ONLY".equals(mode) && !"APPLICATION_REQUIRED".equals(mode),
        o.available());
  }
}

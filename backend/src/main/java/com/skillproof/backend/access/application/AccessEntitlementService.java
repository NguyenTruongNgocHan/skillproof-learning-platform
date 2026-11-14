package com.skillproof.backend.access.application;

import com.skillproof.backend.access.contract.AccessEntitlementQuery;
import com.skillproof.backend.access.infrastructure.persistence.AccessGrantRepository;
import com.skillproof.backend.commerce.contract.ProductOfferQuery;
import com.skillproof.backend.commerce.domain.ProductType;
import com.skillproof.backend.identity.contract.IdentityAccessQuery;
import java.time.Instant;
import java.util.UUID;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;

@Service
public class AccessEntitlementService implements AccessEntitlementQuery {
  @org.springframework.beans.factory.annotation.Autowired
  private com.skillproof.backend.course.contract.CourseEnrollmentContinuity continuity;

  @org.springframework.beans.factory.annotation.Autowired
  private org.springframework.beans.factory.ObjectProvider<
          com.skillproof.backend.access.contract.AccessPolicyQuery>
      policies;

  private final AccessGrantRepository grants;
  private final ProductOfferQuery offers;
  private final IdentityAccessQuery identities;

  public AccessEntitlementService(
      AccessGrantRepository grants, ProductOfferQuery offers, IdentityAccessQuery identities) {
    this.grants = grants;
    this.offers = offers;
    this.identities = identities;
  }

  @Override
  public boolean allowed(UUID learnerId, ProductType type, UUID productId) {
    if (!identities.isActiveLearner(learnerId)) {
      return false;
    }
    var offer = offers.offer(type, productId);
    if (!offer.available()) {
      return false;
    }
    if (type == ProductType.CERTIFICATION) return allowed(learnerId, ProductType.COURSE, productId);
    if (type == ProductType.COURSE && continuity.enrolled(learnerId, productId)) return true;
    String policy = policies == null ? null : policies.getObject().mode(type.name(), productId);
    if (offer.purchasable()
        && offer.priceVnd() == 0
        && (policy == null || "PUBLIC_FREE".equals(policy))) {
      return true;
    }
    return grants
        .findByLearnerIdAndProductTypeAndProductId(learnerId, type.name(), productId)
        .stream()
        .anyMatch(g -> g.effective(Instant.now()));
  }

  @Override
  public boolean explicitEffective(UUID learner, ProductType type, UUID product) {
    return identities.isActiveLearner(learner)
        && grants.findByLearnerIdAndProductTypeAndProductId(learner, type.name(), product).stream()
            .anyMatch(g -> g.effective(Instant.now()));
  }

  @Override
  public void require(UUID learnerId, ProductType type, UUID productId) {
    if (!allowed(learnerId, type, productId)) {
      throw new AccessDeniedException("Access entitlement required");
    }
  }
}

package com.skillproof.backend.organization.contract;

import java.util.UUID;

public interface ScopedAuthorityQuery {
  boolean allowed(UUID actor, UUID organization, String action, String scope, UUID resource);

  default void require(UUID actor, UUID org, String action, String scope, UUID resource) {
    com.skillproof.backend.common.feature.FeatureSupport.allow(
        allowed(actor, org, action, scope, resource));
  }
}

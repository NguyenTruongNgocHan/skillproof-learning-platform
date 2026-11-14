package com.skillproof.backend.community.contract;

import java.util.UUID;

public interface CommunityOfferQuery {
  com.skillproof.backend.commerce.contract.ProductOfferQuery.Offer offer(UUID revision);
}

package com.skillproof.backend.access.contract;

import java.util.UUID;

public interface AccessPolicyQuery {
  String mode(String type, UUID product);
}

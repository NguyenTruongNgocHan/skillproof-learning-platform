package com.skillproof.backend.identity.contract;

import java.util.UUID;

public interface SessionAccessQuery {
  boolean active(UUID actor, UUID session);
}

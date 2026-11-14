package com.skillproof.backend.operations.contract;

import java.util.UUID;

public interface GovernanceReadAudit {
  void record(UUID actor, UUID organization, UUID target, String purpose);
}

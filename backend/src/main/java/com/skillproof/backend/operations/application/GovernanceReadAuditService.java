package com.skillproof.backend.operations.application;

import static com.skillproof.backend.common.feature.FeatureSupport.*;

import com.skillproof.backend.operations.contract.*;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;

@Service
public class GovernanceReadAuditService implements GovernanceReadAudit {
  private final ActivityJournal journal;

  public GovernanceReadAuditService(ActivityJournal j) {
    journal = j;
  }

  @Transactional(propagation = Propagation.REQUIRES_NEW)
  public void record(UUID actor, UUID organization, UUID target, String purpose) {
    journal.record(actor, organization, "GOVERNANCE_PRIVATE_READ", target, text(purpose, 1000));
  }
}

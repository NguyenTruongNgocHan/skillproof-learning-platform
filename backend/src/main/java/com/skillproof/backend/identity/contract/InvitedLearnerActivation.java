package com.skillproof.backend.identity.contract;

import java.util.UUID;

public interface InvitedLearnerActivation {
  UUID createVerified(String email, String name, String password);
}

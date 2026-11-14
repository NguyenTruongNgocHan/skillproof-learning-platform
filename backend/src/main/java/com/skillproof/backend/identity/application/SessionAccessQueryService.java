package com.skillproof.backend.identity.application;

import com.skillproof.backend.identity.contract.*;
import com.skillproof.backend.identity.infrastructure.AuthSessionRepository;
import java.time.Instant;
import java.util.UUID;
import org.springframework.stereotype.Service;

@Service
public class SessionAccessQueryService implements SessionAccessQuery {
  private final AuthSessionRepository sessions;
  private final IdentityAccessQuery users;

  public SessionAccessQueryService(AuthSessionRepository s, IdentityAccessQuery u) {
    sessions = s;
    users = u;
  }

  public boolean active(UUID actor, UUID session) {
    return users.isActiveLearner(actor)
        && sessions
            .findById(session)
            .filter(s -> s.getUserAccountId().equals(actor) && s.isUsable(Instant.now()))
            .isPresent();
  }
}

package com.skillproof.backend.identity.application;

import static com.skillproof.backend.common.feature.FeatureSupport.*;

import com.skillproof.backend.identity.contract.InvitedLearnerActivation;
import com.skillproof.backend.identity.domain.*;
import com.skillproof.backend.identity.infrastructure.UserAccountRepository;
import java.time.Instant;
import java.util.*;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;

@Service
public class InvitedLearnerActivationService implements InvitedLearnerActivation {
  private final UserAccountRepository accounts;
  private final PasswordEncoder passwords;

  public InvitedLearnerActivationService(UserAccountRepository a, PasswordEncoder p) {
    accounts = a;
    passwords = p;
  }

  @Transactional(propagation = Propagation.MANDATORY)
  public UUID createVerified(String email, String name, String password) {
    check(!accounts.existsByEmail(email), "ACCOUNT_EXISTS_LOGIN_REQUIRED");
    text(name, 100);
    check(name.trim().length() >= 2, "DISPLAY_NAME_TOO_SHORT");
    check(
        password != null
            && password.length() >= 12
            && password.getBytes(java.nio.charset.StandardCharsets.UTF_8).length <= 72
            && password.matches("(?s).*?[a-z].*")
            && password.matches("(?s).*?[A-Z].*")
            && password.matches("(?s).*?[0-9].*")
            && password.matches("(?s).*?[^A-Za-z0-9].*"),
        "PASSWORD_POLICY");
    var user = UserAccount.newLearner(email, passwords.encode(password), name.trim());
    user.verifyEmail(Instant.now());
    return accounts.saveAndFlush(user).getId();
  }
}

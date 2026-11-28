package com.skillproof.backend.operations.application;

import com.skillproof.backend.common.domain.BusinessException;
import com.skillproof.backend.identity.application.IdentityStore;
import com.skillproof.backend.identity.domain.AuthenticatedActor;
import com.skillproof.backend.identity.domain.UserRole;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Set;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AdminAccountService {
  private final IdentityStore users;
  private final AdminAccountStore adminAccounts;
  private final String bootstrapSecret;

  public AdminAccountService(IdentityStore users, AdminAccountStore adminAccounts,
      @Value("${security.bootstrap-admin-secret:}") String bootstrapSecret) {
    this.users = users;
    this.adminAccounts = adminAccounts;
    this.bootstrapSecret = bootstrapSecret;
  }

  @Transactional
  public void bootstrapFirstAdmin(String email, String suppliedSecret) {
    if (bootstrapSecret.isBlank() || !MessageDigest.isEqual(
        bootstrapSecret.getBytes(StandardCharsets.UTF_8), suppliedSecret.getBytes(StandardCharsets.UTF_8))) {
      throw BusinessException.unauthorized("BOOTSTRAP_SECRET_INVALID", "Admin bootstrap is not authorized");
    }
    adminAccounts.lockBootstrapWindow();
    if (adminAccounts.activeAdminCount() > 0) {
      throw BusinessException.conflict("ADMIN_ALREADY_BOOTSTRAPPED", "An active administrator already exists");
    }
    var account = users.byEmail(email).orElseThrow(() -> notEligible());
    if (!adminAccounts.promoteFirstVerifiedActiveAccount(email)) throw notEligible();
    users.audit(account.id(), "FIRST_ADMIN_BOOTSTRAPPED", "SUCCESS", null, null, null);
  }

  @Transactional
  public void changeRole(AuthenticatedActor actor, UUID targetId, UserRole role) {
    adminAccounts.lockBootstrapWindow();
    ensureNotSelf(actor, targetId, "SELF_ROLE_CHANGE_FORBIDDEN");
    var target = users.byId(targetId).orElseThrow(() -> accountMissing());
    if (target.role() == UserRole.ADMIN && role != UserRole.ADMIN
        && adminAccounts.activeAdminCount() <= 1) {
      throw BusinessException.conflict("LAST_ADMIN_PROTECTED", "The last active administrator cannot be demoted");
    }
    adminAccounts.changeRole(targetId, role.name());
    users.audit(actor.userId(), "ADMIN_ROLE_CHANGED", "SUCCESS", targetId.toString(), null, null);
  }

  @Transactional
  public void changeStatus(AuthenticatedActor actor, UUID targetId, String status) {
    adminAccounts.lockBootstrapWindow();
    ensureNotSelf(actor, targetId, "SELF_STATUS_CHANGE_FORBIDDEN");
    if (!Set.of("ACTIVE", "DISABLED").contains(status)) {
      throw BusinessException.badRequest("ACCOUNT_STATUS_INVALID", "Admin may set status to ACTIVE or DISABLED");
    }
    var target = users.byId(targetId).orElseThrow(() -> accountMissing());
    if (status.equals("ACTIVE") && !users.isVerified(targetId)) {
      throw BusinessException.conflict("EMAIL_NOT_VERIFIED", "Only a verified account can be activated");
    }
    if (target.role() == UserRole.ADMIN && status.equals("DISABLED")
        && adminAccounts.activeAdminCount() <= 1) {
      throw BusinessException.conflict("LAST_ADMIN_PROTECTED", "The last active administrator cannot be disabled");
    }
    adminAccounts.changeStatus(targetId, status);
    if (status.equals("DISABLED")) users.revokeAllSessions(targetId);
    users.audit(actor.userId(), "ADMIN_STATUS_CHANGED", "SUCCESS", targetId + ":" + status, null, null);
  }

  private void ensureNotSelf(AuthenticatedActor actor, UUID targetId, String code) {
    if (actor.userId().equals(targetId)) {
      throw BusinessException.badRequest(code, "Administrators cannot change their own role or status");
    }
  }
  private BusinessException accountMissing() {
    return BusinessException.notFound("ACCOUNT_NOT_FOUND", "Account was not found");
  }
  private BusinessException notEligible() {
    return BusinessException.conflict(
        "BOOTSTRAP_ACCOUNT_NOT_ELIGIBLE", "A verified active account with this email is required");
  }
}

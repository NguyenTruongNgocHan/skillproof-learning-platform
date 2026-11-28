package com.skillproof.backend.operations.application;

import java.util.UUID;

public interface AdminAccountStore {
  void lockBootstrapWindow();
  int activeAdminCount();
  boolean promoteFirstVerifiedActiveAccount(String email);
  void changeRole(UUID userId, String role);
  void changeStatus(UUID userId, String status);
}

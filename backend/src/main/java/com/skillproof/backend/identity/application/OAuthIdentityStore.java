package com.skillproof.backend.identity.application;

public interface OAuthIdentityStore {
  IdentityStore.Account resolveOrCreateGoogleAccount(String subject, String email, String displayName);
}

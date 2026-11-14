package com.skillproof.backend.blockchain.contract;

import java.util.*;

/** Read/encode only. No private key or server-side signing capability. */
public interface CredentialProofPort {
  record Proof(String hash, String issuer, long expiresAt, boolean revoked, boolean exists) {}

  String signer(String issuer);

  String administrator();

  long authorizationNonce(String issuer);

  String authorizationData(String issuer, String signer, long nonce, long deadline);

  String issueData(String key, String digest, String issuer, long expiresAt, long deadline);

  String revokeData(String key);

  boolean transactionMatches(String transaction, String from, String input);

  boolean confirmed(String transaction);

  boolean reverted(String transaction);

  String transactionFor(String key, String action);

  long blockNumber(String transaction);

  Proof read(String key);

  long chainId();

  String contractAddress();
}

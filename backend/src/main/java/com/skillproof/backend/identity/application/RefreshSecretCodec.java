package com.skillproof.backend.identity.application;
public interface RefreshSecretCodec { String generate(); String hash(String raw); }

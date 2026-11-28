package com.skillproof.backend.identity.application;
public interface PasswordHasher { String hash(String raw); boolean matches(String raw,String hash); }

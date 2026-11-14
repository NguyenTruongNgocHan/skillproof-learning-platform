package com.skillproof.backend.common.feature;

import com.skillproof.backend.common.exception.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import org.springframework.security.access.AccessDeniedException;

/** Technical helpers only; owning application services retain business decisions. */
public final class FeatureSupport {
  private FeatureSupport() {}

  public static void check(boolean value, String code) {
    if (!value) throw new ConflictException(code, code);
  }

  public static void allow(boolean value) {
    if (!value) throw new AccessDeniedException("Resource authority required");
  }

  public static String text(String value, int max) {
    if (value == null || value.isBlank() || value.length() > max)
      throw new BadRequestException("INVALID_TEXT", "Required text exceeds bounds");
    return value.trim();
  }

  public static String hash(String value) {
    try {
      return HexFormat.of()
          .formatHex(
              MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));
    } catch (java.security.NoSuchAlgorithmException e) {
      throw new IllegalStateException(e);
    }
  }

  public static UUID id(Map<String, Object> row, String key) {
    return (UUID) row.get(key);
  }

  public static String token() {
    byte[] b = new byte[32];
    new java.security.SecureRandom().nextBytes(b);
    return Base64.getUrlEncoder().withoutPadding().encodeToString(b);
  }

  public static int limit(int size) {
    return Math.min(100, Math.max(1, size));
  }
}

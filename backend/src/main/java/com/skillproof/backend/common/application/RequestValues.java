package com.skillproof.backend.common.application;

import com.skillproof.backend.common.domain.BusinessException;
import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;

/** Small, explicit parsing helpers for map-based command payloads. */
public final class RequestValues {
  private RequestValues() {}

  public static String requiredText(Map<String, Object> body, String key, int maxLength) {
    Object value = body.get(key);
    if (!(value instanceof String text) || text.isBlank() || text.length() > maxLength) {
      throw BusinessException.badRequest("INVALID_" + key.toUpperCase(), key + " is required and must be at most " + maxLength + " characters");
    }
    return text.trim();
  }

  public static String optionalText(Map<String, Object> body, String key, int maxLength) {
    Object value = body.get(key);
    if (value == null) return null;
    if (!(value instanceof String text) || text.length() > maxLength) {
      throw BusinessException.badRequest("INVALID_" + key.toUpperCase(), key + " must be a string of at most " + maxLength + " characters");
    }
    return text.trim().isEmpty() ? null : text.trim();
  }

  public static UUID uuid(Map<String, Object> body, String key, boolean required) {
    Object value = body.get(key);
    if (value == null && !required) return null;
    try { return UUID.fromString(String.valueOf(value)); }
    catch (RuntimeException ex) { throw BusinessException.badRequest("INVALID_" + key.toUpperCase(), key + " must be a UUID"); }
  }

  public static long longValue(Map<String, Object> body, String key, long fallback, long min, long max) {
    Object value = body.get(key);
    if (value == null) return fallback;
    try {
      long parsed = Long.parseLong(String.valueOf(value));
      if (parsed < min || parsed > max) throw new NumberFormatException();
      return parsed;
    } catch (NumberFormatException ex) {
      throw BusinessException.badRequest("INVALID_" + key.toUpperCase(), key + " is outside the allowed range");
    }
  }

  public static BigDecimal decimal(Map<String, Object> body, String key, BigDecimal fallback, BigDecimal min, BigDecimal max) {
    Object value = body.get(key);
    if (value == null) return fallback;
    try {
      BigDecimal parsed = new BigDecimal(String.valueOf(value));
      if (parsed.compareTo(min) < 0 || parsed.compareTo(max) > 0) throw new NumberFormatException();
      return parsed;
    } catch (NumberFormatException ex) {
      throw BusinessException.badRequest("INVALID_" + key.toUpperCase(), key + " is outside the allowed range");
    }
  }

  public static boolean bool(Map<String, Object> body, String key, boolean fallback) {
    Object value = body.get(key);
    if (value == null) return fallback;
    if (value instanceof Boolean b) return b;
    throw BusinessException.badRequest("INVALID_" + key.toUpperCase(), key + " must be boolean");
  }
}

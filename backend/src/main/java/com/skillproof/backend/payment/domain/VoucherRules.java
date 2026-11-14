package com.skillproof.backend.payment.domain;

/**
 * Integer VND only. Percent uses basis points, rounds discount down; never rounds up buyer charge.
 */
public final class VoucherRules {
  private VoucherRules() {}

  public static long discount(long price, String kind, long value, Long maximum) {
    if (price < 0
        || value < 1
        || !("FIXED".equals(kind) || "PERCENT".equals(kind))
        || ("PERCENT".equals(kind) && value > 10000)
        || maximum != null && maximum < 1)
      throw new IllegalArgumentException("VOUCHER_RULE_INVALID");
    long result = "FIXED".equals(kind) ? value : Math.multiplyExact(price, value) / 10000;
    return Math.min(price, maximum == null ? result : Math.min(result, maximum));
  }

  public static boolean payable(long amount) {
    return amount == 0 || amount >= 5000 && amount <= 1000000000L;
  }
}

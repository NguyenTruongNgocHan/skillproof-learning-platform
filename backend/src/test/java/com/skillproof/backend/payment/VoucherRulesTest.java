package com.skillproof.backend.payment;

import static org.junit.jupiter.api.Assertions.*;

import com.skillproof.backend.payment.domain.VoucherRules;
import org.junit.jupiter.api.Test;

class VoucherRulesTest {
  @Test
  void fixedDiscountNeverCreatesNegativeCharge() {
    assertEquals(20000, VoucherRules.discount(20000, "FIXED", 30000, null));
  }

  @Test
  void percentRoundsDownDiscountAndAppliesCap() {
    assertEquals(3333, VoucherRules.discount(10001, "PERCENT", 3333, null));
    assertEquals(2000, VoucherRules.discount(10000, "PERCENT", 5000, 2000L));
  }

  @Test
  void fullDiscountIsAValidFreeCheckout() {
    assertEquals(10000, VoucherRules.discount(10000, "PERCENT", 10000, null));
    assertTrue(VoucherRules.payable(0));
  }

  @Test
  void providerMinimumIsNotSilentlyRounded() {
    assertFalse(VoucherRules.payable(4999));
    assertTrue(VoucherRules.payable(5000));
    assertFalse(VoucherRules.payable(-1));
  }

  @Test
  void invalidRulesAreRejected() {
    assertThrows(
        IllegalArgumentException.class, () -> VoucherRules.discount(10000, "PERCENT", 10001, null));
    assertThrows(
        IllegalArgumentException.class, () -> VoucherRules.discount(10000, "FIXED", -1, null));
  }
}

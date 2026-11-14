package com.skillproof.backend.common.feature;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class FeatureSupportTest {
  @Test
  void sha256HasStableUtf8Encoding() {
    assertEquals(
        "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
        FeatureSupport.hash("abc"));
  }

  @Test
  void blankTextIsNotAnAllowedBusinessValue() {
    assertThrows(
        com.skillproof.backend.common.exception.BadRequestException.class,
        () -> FeatureSupport.text("  ", 20));
  }

  @Test
  void opaqueTokensContainEnoughRandomBytes() {
    String token = FeatureSupport.token();
    assertEquals(32, java.util.Base64.getUrlDecoder().decode(token).length);
    assertNotEquals(token, FeatureSupport.token());
  }
}

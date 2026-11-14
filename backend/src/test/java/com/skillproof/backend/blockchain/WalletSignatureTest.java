package com.skillproof.backend.blockchain;

import static org.junit.jupiter.api.Assertions.*;

import com.skillproof.backend.blockchain.domain.WalletSignature;
import java.nio.charset.StandardCharsets;
import java.util.HexFormat;
import org.junit.jupiter.api.Test;
import org.web3j.crypto.*;

class WalletSignatureTest {
  private final Credentials signer = Credentials.create("1");

  private String sign(String message) {
    var s =
        Sign.signPrefixedMessage(message.getBytes(StandardCharsets.UTF_8), signer.getEcKeyPair());
    return "0x"
        + HexFormat.of().formatHex(s.getR())
        + HexFormat.of().formatHex(s.getS())
        + HexFormat.of().formatHex(s.getV());
  }

  @Test
  void acceptsEip191OwnershipProof() {
    String m = "SkillProof organization A nonce 1 chain 31337";
    assertTrue(WalletSignature.verifies(m, sign(m), signer.getAddress()));
  }

  @Test
  void rejectsReplayAcrossOrganizationOrNonce() {
    String m = "organization A nonce1";
    assertFalse(WalletSignature.verifies("organization B nonce1", sign(m), signer.getAddress()));
    assertFalse(WalletSignature.verifies("organization A nonce2", sign(m), signer.getAddress()));
  }

  @Test
  void rejectsDifferentWalletAndMalformedSignature() {
    assertFalse(
        WalletSignature.verifies("proof", sign("proof"), Credentials.create("2").getAddress()));
    assertFalse(WalletSignature.verifies("proof", "0x00", signer.getAddress()));
  }

  @Test
  void refusesZeroOrNonAddress() {
    assertThrows(
        IllegalArgumentException.class,
        () -> WalletSignature.address("0x0000000000000000000000000000000000000000"));
    assertThrows(IllegalArgumentException.class, () -> WalletSignature.address("not-an-address"));
  }
}

package com.skillproof.backend.blockchain.domain;

import java.nio.charset.StandardCharsets;
import java.util.*;
import org.web3j.crypto.*;

/** EIP-191 personal_sign ownership challenge; accepts canonical 65-byte EOA signatures only. */
public final class WalletSignature {
  private WalletSignature() {}

  public static String address(String value) {
    if (value == null
        || !value.matches("0x[0-9a-fA-F]{40}")
        || value.equalsIgnoreCase("0x0000000000000000000000000000000000000000"))
      throw new IllegalArgumentException("WALLET_ADDRESS_INVALID");
    return value.toLowerCase(Locale.ROOT);
  }

  public static boolean verifies(String message, String signature, String expected) {
    try {
      if (signature == null || !signature.matches("0x[0-9a-fA-F]{130}")) return false;
      byte[] b = HexFormat.of().parseHex(signature.substring(2));
      int v = b[64] & 255;
      if (v < 27) v += 27;
      if (v != 27 && v != 28) return false;
      var s =
          new Sign.SignatureData(
              (byte) v, Arrays.copyOfRange(b, 0, 32), Arrays.copyOfRange(b, 32, 64));
      var recovered = Sign.signedPrefixedMessageToKey(message.getBytes(StandardCharsets.UTF_8), s);
      return address(expected).equalsIgnoreCase("0x" + Keys.getAddress(recovered));
    } catch (Exception e) {
      return false;
    }
  }
}

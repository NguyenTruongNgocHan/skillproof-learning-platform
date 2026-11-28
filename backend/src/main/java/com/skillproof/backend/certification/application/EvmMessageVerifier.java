package com.skillproof.backend.certification.application;

import com.skillproof.backend.common.domain.BusinessException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import org.web3j.crypto.Keys;
import org.web3j.crypto.Sign;
import org.web3j.utils.Numeric;

final class EvmMessageVerifier {
  private EvmMessageVerifier() {}
  static String recoverPersonalSigner(String message,String signature){
    try{byte[] raw=Numeric.hexStringToByteArray(signature);if(raw.length!=65)throw new IllegalArgumentException("signature length");byte v=raw[64];if(v<27)v+=27;Sign.SignatureData sig=new Sign.SignatureData(v,Arrays.copyOfRange(raw,0,32),Arrays.copyOfRange(raw,32,64));return "0x"+Keys.getAddress(Sign.signedPrefixedMessageToKey(message.getBytes(StandardCharsets.UTF_8),sig));}
    catch(Exception ex){throw BusinessException.badRequest("INVALID_WALLET_SIGNATURE","Could not recover wallet address from signature");}
  }
}

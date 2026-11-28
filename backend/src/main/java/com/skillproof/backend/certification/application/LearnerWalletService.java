package com.skillproof.backend.certification.application;

import com.skillproof.backend.certification.infrastructure.LearnerWalletRepository;
import com.skillproof.backend.common.domain.BusinessException;
import com.skillproof.backend.identity.domain.AuthenticatedActor;
import com.skillproof.backend.identity.domain.UserRole;
import com.skillproof.backend.identity.application.LearningAccountPolicy;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.web3j.crypto.Keys;
import org.web3j.crypto.Sign;
import org.web3j.utils.Numeric;

@Service
public class LearnerWalletService {
  private final LearnerWalletRepository repo; private final String chainId; private final SecureRandom random=new SecureRandom();
  public LearnerWalletService(LearnerWalletRepository repo,@Value("${skillproof.blockchain.chain-id:31337}")String chainId){this.repo=repo;this.chainId=normalize(chainId);}
  @Transactional public Map<String,Object> challenge(AuthenticatedActor actor,Map<String,Object> body){requireLearner(actor);String requested=normalize(required(body,"chainId",80));if(!requested.equals(chainId))throw BusinessException.badRequest("CHAIN_ID_NOT_SUPPORTED","Wallet must use the configured certificate chain");String address=required(body,"walletAddress",100);if(!address.matches("(?i)0x[0-9a-f]{40}"))throw BusinessException.badRequest("INVALID_WALLET_ADDRESS","Expected an EVM wallet address");address=address.toLowerCase(Locale.ROOT);byte[] nonce=new byte[24];random.nextBytes(nonce);String challenge="SkillProof learner wallet proof "+UUID.randomUUID()+" "+HexFormat.of().formatHex(nonce)+" for "+address;String hash=sha(challenge);UUID id=repo.challenge(actor.userId(),chainId,address,hash);Map<String,Object> out=new LinkedHashMap<>();out.put("walletBindingId",id);out.put("chainId",chainId);out.put("walletAddress",address);out.put("challenge",challenge);out.put("expiresInSeconds",600);return out;}
  @Transactional public void verify(AuthenticatedActor actor,UUID id,Map<String,Object> body){requireLearner(actor);Map<String,Object>w=repo.binding(id,actor.userId());String challenge=required(body,"challenge",1000),signature=required(body,"signature",256);Object expiry=w.get("challenge_expires_at");if(expiry==null||!instant(expiry).isAfter(java.time.Instant.now())||!MessageDigest.isEqual(String.valueOf(w.get("challenge_hash")).getBytes(StandardCharsets.UTF_8),sha(challenge).getBytes(StandardCharsets.UTF_8)))throw BusinessException.badRequest("WALLET_CHALLENGE_INVALID","Challenge is invalid or expired");if(!recover(challenge,signature).equalsIgnoreCase(String.valueOf(w.get("wallet_address"))))throw BusinessException.forbidden("WALLET_SIGNATURE_INVALID","Signature does not match learner wallet");repo.verify(id);}
  private java.time.Instant instant(Object x){if(x instanceof java.sql.Timestamp t)return t.toInstant();if(x instanceof java.time.OffsetDateTime o)return o.toInstant();if(x instanceof java.time.Instant i)return i;throw BusinessException.badRequest("INVALID_TIMESTAMP","Wallet challenge timestamp is invalid");}
  private void requireLearner(AuthenticatedActor a){LearningAccountPolicy.requireLearningCapability(a);}
  private String required(Map<String,Object>b,String key,int max){Object v=b.get(key);if(v==null||String.valueOf(v).isBlank()||String.valueOf(v).length()>max)throw BusinessException.badRequest("INVALID_"+key.toUpperCase(),key+" is required");return String.valueOf(v).trim();}
  private String normalize(String value){try{String v=value.startsWith("0x")?value.substring(2):value;return new java.math.BigInteger(v,value.startsWith("0x")?16:10).toString(10);}catch(Exception e){throw BusinessException.badRequest("INVALID_CHAIN_ID","Chain ID must be numeric");}}
  private String sha(String v){try{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(v.getBytes(StandardCharsets.UTF_8)));}catch(Exception e){throw new IllegalStateException(e);}}
  private String recover(String msg,String signature){try{byte[] raw=Numeric.hexStringToByteArray(signature);if(raw.length!=65)throw new IllegalArgumentException();byte v=raw[64];if(v<27)v+=27;var sig=new Sign.SignatureData(v,Arrays.copyOfRange(raw,0,32),Arrays.copyOfRange(raw,32,64));return "0x"+Keys.getAddress(Sign.signedPrefixedMessageToKey(msg.getBytes(StandardCharsets.UTF_8),sig));}catch(Exception e){throw BusinessException.badRequest("INVALID_WALLET_SIGNATURE","Could not recover learner wallet from signature");}}
}

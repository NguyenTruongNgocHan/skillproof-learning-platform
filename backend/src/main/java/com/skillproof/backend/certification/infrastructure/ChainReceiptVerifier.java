package com.skillproof.backend.certification.infrastructure;

import com.skillproof.backend.common.domain.BusinessException;
import java.math.BigInteger;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.web3j.crypto.Hash;
import org.web3j.protocol.Web3j;
import org.web3j.protocol.core.methods.response.Log;
import org.web3j.protocol.core.methods.response.TransactionReceipt;
import org.web3j.protocol.http.HttpService;
import org.web3j.utils.Numeric;

@Component
public class ChainReceiptVerifier implements AutoCloseable {
  private static final String ISSUE_TOPIC=Hash.sha3String("CertificateIssued(uint256,address,bytes32,bytes32,string)");
  private static final String REVOKE_TOPIC=Hash.sha3String("CertificateRevoked(uint256,bytes32,string)");
  private final String rpc; private Web3j client;
  public ChainReceiptVerifier(@Value("${skillproof.blockchain.rpc-url:}")String rpc){this.rpc=rpc;}

  public synchronized void requireCertificateEvent(String txHash,String expectedContract,String expectedIssuer,
      String operationType,String expectedKey,String expectedDigest,String expectedChainId,
      String expectedTokenId,String expectedLearner){
    if(rpc.isBlank())throw BusinessException.conflict("BLOCKCHAIN_RPC_NOT_CONFIGURED","Blockchain RPC endpoint is not configured");
    try{
      if(client==null)client=Web3j.build(new HttpService(rpc));
      String actualChain=client.ethChainId().sendAsync().get(12,TimeUnit.SECONDS).getChainId().toString(16);
      String normalizedExpected=expectedChainId.startsWith("0x")?Numeric.cleanHexPrefix(expectedChainId):new BigInteger(expectedChainId).toString(16);
      if(!Numeric.cleanHexPrefix(actualChain).equalsIgnoreCase(normalizedExpected))throw BusinessException.conflict("CHAIN_ID_MISMATCH","RPC endpoint is connected to a different blockchain");
      TransactionReceipt receipt=client.ethGetTransactionReceipt(txHash).sendAsync().get(12,TimeUnit.SECONDS).getTransactionReceipt().orElseThrow(()->BusinessException.conflict("CHAIN_TX_NOT_CONFIRMED","Transaction receipt is not available yet"));
      if(!"0x1".equalsIgnoreCase(receipt.getStatus()))throw BusinessException.conflict("CHAIN_TX_FAILED","Blockchain transaction failed");
      if(expectedContract==null||!expectedContract.equalsIgnoreCase(receipt.getTo()))throw BusinessException.conflict("CHAIN_CONTRACT_MISMATCH","Transaction did not target the configured ERC-721 contract");
      if(expectedIssuer==null||!expectedIssuer.equalsIgnoreCase(receipt.getFrom()))throw BusinessException.conflict("CHAIN_SIGNER_MISMATCH","Transaction was not signed by the verified organization issuer wallet");
      boolean event=receipt.getLogs().stream().filter(l->expectedContract.equalsIgnoreCase(l.getAddress())).anyMatch(l->matches(l,operationType,expectedKey,expectedDigest,expectedTokenId,expectedLearner));
      if(!event)throw BusinessException.conflict("CHAIN_EVENT_MISMATCH","Receipt does not contain the expected ERC-721 certificate event");
    }catch(BusinessException e){throw e;}catch(Exception e){throw BusinessException.conflict("CHAIN_RPC_FAILURE","Could not verify the blockchain transaction receipt");}
  }
  private boolean matches(Log log,String operation,String key,String digest,String tokenId,String learner){
    List<String> topics=log.getTopics();if(topics==null||topics.size()<2)return false;String normalizedKey=word(key),normalizedToken=word(tokenId);
    if("ISSUE".equals(operation)){
      if(topics.size()<4||!ISSUE_TOPIC.equalsIgnoreCase(topics.get(0)))return false;
      String recipient="0x"+Numeric.cleanHexPrefix(topics.get(2)).substring(24);
      String data=Numeric.cleanHexPrefix(log.getData());return normalizedToken.equalsIgnoreCase(word(topics.get(1)))&&recipient.equalsIgnoreCase(learner)&&normalizedKey.equalsIgnoreCase(word(topics.get(3)))&&data!=null&&data.length()>=64&&word(digest).equalsIgnoreCase("0x"+data.substring(0,64));
    }
    return "REVOKE".equals(operation)&&topics.size()>=3&&REVOKE_TOPIC.equalsIgnoreCase(topics.get(0))&&normalizedToken.equalsIgnoreCase(word(topics.get(1)))&&normalizedKey.equalsIgnoreCase(word(topics.get(2)));
  }
  public synchronized void requireRevertedTransaction(String txHash,String expectedContract,String expectedIssuer,String expectedChainId){
    if(rpc.isBlank())throw BusinessException.conflict("BLOCKCHAIN_RPC_NOT_CONFIGURED","Blockchain RPC endpoint is not configured");
    try{if(client==null)client=Web3j.build(new HttpService(rpc));String actual=client.ethChainId().sendAsync().get(12,TimeUnit.SECONDS).getChainId().toString(16);String expected=expectedChainId.startsWith("0x")?Numeric.cleanHexPrefix(expectedChainId):new BigInteger(expectedChainId).toString(16);if(!Numeric.cleanHexPrefix(actual).equalsIgnoreCase(expected))throw BusinessException.conflict("CHAIN_ID_MISMATCH","RPC endpoint is connected to a different blockchain");TransactionReceipt receipt=client.ethGetTransactionReceipt(txHash).sendAsync().get(12,TimeUnit.SECONDS).getTransactionReceipt().orElseThrow(()->BusinessException.conflict("CHAIN_TX_NOT_CONFIRMED","Transaction receipt is not available yet"));if(!expectedContract.equalsIgnoreCase(receipt.getTo())||!expectedIssuer.equalsIgnoreCase(receipt.getFrom()))throw BusinessException.conflict("CHAIN_TX_IDENTITY_MISMATCH","Failed transaction did not target this operation's contract and issuer");if(!"0x0".equalsIgnoreCase(receipt.getStatus()))throw BusinessException.conflict("CHAIN_TX_NOT_FAILED","Only a reverted transaction can be retried");}catch(BusinessException e){throw e;}catch(Exception e){throw BusinessException.conflict("CHAIN_RPC_FAILURE","Could not inspect the previous blockchain transaction");}
  }
  private String word(String value){String clean=Numeric.cleanHexPrefix(value==null?"":value).toLowerCase();if(clean.length()>64)clean=clean.substring(clean.length()-64);return "0x"+"0".repeat(Math.max(0,64-clean.length()))+clean;}
  @Override public synchronized void close(){if(client!=null)client.shutdown();}
}

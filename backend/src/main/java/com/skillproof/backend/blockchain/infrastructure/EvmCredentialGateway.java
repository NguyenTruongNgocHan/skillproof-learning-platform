package com.skillproof.backend.blockchain.infrastructure;

import com.skillproof.backend.blockchain.contract.CredentialProofPort;
import java.math.BigInteger;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.web3j.abi.*;
import org.web3j.abi.datatypes.*;
import org.web3j.abi.datatypes.generated.*;
import org.web3j.protocol.Web3j;
import org.web3j.protocol.core.DefaultBlockParameter;
import org.web3j.protocol.http.HttpService;

/**
 * EVM reader/transaction encoder. Organizations and registry administrator sign in their own
 * wallets.
 */
@Component
@ConditionalOnProperty(name = "skillproof.blockchain.enabled", havingValue = "true")
public class EvmCredentialGateway implements CredentialProofPort {
  private final Web3j web;
  private final String address;
  private final long chain, deployment;
  private final int depth;

  public EvmCredentialGateway(
      @Value("${skillproof.blockchain.rpc-url}") String rpc,
      @Value("${skillproof.blockchain.contract-address}") String contract,
      @Value("${skillproof.blockchain.chain-id}") long chain,
      @Value("${skillproof.blockchain.confirmations:2}") int depth,
      @Value("${skillproof.blockchain.deployment-block:0}") long deployment) {
    if (!contract.matches("0x[0-9a-fA-F]{40}") || chain < 1 || depth < 1 || deployment < 0)
      throw new IllegalArgumentException("Invalid registry network configuration");
    web =
        Web3j.build(
            new HttpService(
                rpc,
                new okhttp3.OkHttpClient.Builder()
                    .callTimeout(java.time.Duration.ofSeconds(15))
                    .build(),
                false));
    address = contract.toLowerCase(Locale.ROOT);
    this.chain = chain;
    this.depth = depth;
    this.deployment = deployment;
  }

  private Bytes32 bytes(String value) {
    return new Bytes32(HexFormat.of().parseHex(value));
  }

  private void network() throws java.io.IOException {
    if (!BigInteger.valueOf(chain).equals(web.ethChainId().send().getChainId()))
      throw new IllegalStateException("RPC_CHAIN_MISMATCH");
  }

  private BigInteger height() throws java.io.IOException {
    return web.ethBlockNumber()
        .send()
        .getBlockNumber()
        .subtract(BigInteger.valueOf(depth - 1))
        .max(BigInteger.ZERO);
  }

  private List<Type> call(Function function) {
    try {
      network();
      var result =
          web.ethCall(
                  org.web3j.protocol.core.methods.request.Transaction.createEthCallTransaction(
                      null, address, FunctionEncoder.encode(function)),
                  DefaultBlockParameter.valueOf(height()))
              .send();
      if (result.hasError() || result.isReverted())
        throw new IllegalStateException("REGISTRY_CALL_FAILED");
      var out = FunctionReturnDecoder.decode(result.getValue(), function.getOutputParameters());
      if (out.size() != function.getOutputParameters().size())
        throw new IllegalStateException("REGISTRY_ABI_MISMATCH");
      return out;
    } catch (java.io.IOException e) {
      throw new IllegalStateException("RPC_UNAVAILABLE", e);
    }
  }

  public String signer(String issuer) {
    return call(new Function(
            "issuerSigner", List.of(bytes(issuer)), List.of(new TypeReference<Address>() {})))
        .getFirst()
        .getValue()
        .toString()
        .toLowerCase(Locale.ROOT);
  }

  public String administrator() {
    return call(new Function("administrator", List.of(), List.of(new TypeReference<Address>() {})))
        .getFirst()
        .getValue()
        .toString()
        .toLowerCase(Locale.ROOT);
  }

  public long authorizationNonce(String issuer) {
    return ((BigInteger)
            call(new Function(
                    "authorizationNonce",
                    List.of(bytes(issuer)),
                    List.of(new TypeReference<Uint256>() {})))
                .getFirst()
                .getValue())
        .longValueExact();
  }

  public String authorizationData(String issuer, String signer, long nonce, long deadline) {
    return FunctionEncoder.encode(
        new Function(
            "authorize",
            List.of(
                bytes(issuer),
                new Address(signer),
                new Uint256(BigInteger.valueOf(nonce)),
                new Uint256(BigInteger.valueOf(deadline))),
            List.of()));
  }

  public String issueData(String key, String digest, String issuer, long expiry, long deadline) {
    return FunctionEncoder.encode(
        new Function(
            "issue",
            List.of(
                bytes(key),
                bytes(digest),
                bytes(issuer),
                new Uint256(BigInteger.valueOf(expiry)),
                new Uint256(BigInteger.valueOf(deadline))),
            List.of()));
  }

  public String revokeData(String key) {
    return FunctionEncoder.encode(new Function("revoke", List.of(bytes(key)), List.of()));
  }

  public boolean transactionMatches(String hash, String from, String input) {
    try {
      network();
      var tx = web.ethGetTransactionByHash(hash).send().getTransaction();
      return tx.isPresent()
          && address.equalsIgnoreCase(tx.get().getTo())
          && from.equalsIgnoreCase(tx.get().getFrom())
          && input.equalsIgnoreCase(tx.get().getInput())
          && BigInteger.ZERO.equals(tx.get().getValue());
    } catch (java.io.IOException e) {
      throw new IllegalStateException("RPC_UNAVAILABLE", e);
    }
  }

  public boolean confirmed(String hash) {
    try {
      network();
      var receipt = web.ethGetTransactionReceipt(hash).send().getTransactionReceipt();
      if (receipt.isEmpty() || !receipt.get().isStatusOK()) return false;
      var at = receipt.get().getBlockNumber();
      if (at.compareTo(height()) > 0) return false;
      var block =
          web.ethGetBlockByNumber(DefaultBlockParameter.valueOf(at), false).send().getBlock();
      return block != null && receipt.get().getBlockHash().equalsIgnoreCase(block.getHash());
    } catch (java.io.IOException e) {
      throw new IllegalStateException("RPC_UNAVAILABLE", e);
    }
  }

  public boolean reverted(String hash) {
    try {
      network();
      return web.ethGetTransactionReceipt(hash)
          .send()
          .getTransactionReceipt()
          .map(r -> !r.isStatusOK())
          .orElse(false);
    } catch (java.io.IOException e) {
      throw new IllegalStateException("RPC_UNAVAILABLE", e);
    }
  }

  public long blockNumber(String hash) {
    try {
      return web.ethGetTransactionReceipt(hash)
          .send()
          .getTransactionReceipt()
          .orElseThrow()
          .getBlockNumber()
          .longValueExact();
    } catch (java.io.IOException e) {
      throw new IllegalStateException("RPC_UNAVAILABLE", e);
    }
  }

  public Proof read(String key) {
    var out =
        call(
            new Function(
                "proof",
                List.of(bytes(key)),
                List.of(
                    new TypeReference<Bytes32>() {},
                    new TypeReference<Bytes32>() {},
                    new TypeReference<Uint256>() {},
                    new TypeReference<Bool>() {},
                    new TypeReference<Bool>() {})));
    return new Proof(
        HexFormat.of().formatHex((byte[]) out.get(0).getValue()),
        HexFormat.of().formatHex((byte[]) out.get(1).getValue()),
        ((BigInteger) out.get(2).getValue()).longValueExact(),
        (Boolean) out.get(3).getValue(),
        (Boolean) out.get(4).getValue());
  }

  public String transactionFor(String key, String action) {
    try {
      network();
      var end = height();
      for (BigInteger start = BigInteger.valueOf(deployment);
          start.compareTo(end) <= 0;
          start = start.add(BigInteger.valueOf(5000))) {
        var filter =
            new org.web3j.protocol.core.methods.request.EthFilter(
                DefaultBlockParameter.valueOf(start),
                DefaultBlockParameter.valueOf(start.add(BigInteger.valueOf(4999)).min(end)),
                address);
        filter.addSingleTopic(
            org.web3j.crypto.Hash.sha3String(
                action.equals("REVOKE")
                    ? "Revoked(bytes32)"
                    : "Issued(bytes32,bytes32,bytes32,uint256)"));
        filter.addSingleTopic("0x" + key);
        var logs = web.ethGetLogs(filter).send();
        if (logs.hasError()) throw new IllegalStateException("REGISTRY_LOGS_UNAVAILABLE");
        if (!logs.getLogs().isEmpty())
          return ((org.web3j.protocol.core.methods.response.Log) logs.getLogs().getFirst().get())
              .getTransactionHash();
      }
      return null;
    } catch (java.io.IOException e) {
      throw new IllegalStateException("RPC_UNAVAILABLE", e);
    }
  }

  public long chainId() {
    return chain;
  }

  public String contractAddress() {
    return address;
  }

  @jakarta.annotation.PreDestroy
  public void close() {
    web.shutdown();
  }
}

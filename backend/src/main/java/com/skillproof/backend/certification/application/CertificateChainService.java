package com.skillproof.backend.certification.application;

import com.skillproof.backend.certification.infrastructure.CertificationJdbcRepository;
import com.skillproof.backend.certification.infrastructure.ChainReceiptVerifier;
import com.skillproof.backend.common.domain.BusinessException;
import com.skillproof.backend.identity.domain.AuthenticatedActor;
import com.skillproof.backend.organization.application.PermissionService;
import com.skillproof.backend.organization.domain.CoursePermission;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.web3j.abi.FunctionEncoder;
import org.web3j.abi.datatypes.Address;
import org.web3j.abi.datatypes.Function;
import org.web3j.abi.datatypes.Utf8String;
import org.web3j.abi.datatypes.generated.Bytes32;
import org.web3j.abi.datatypes.generated.Uint256;
import org.web3j.abi.TypeReference;
import org.web3j.crypto.Hash;
import org.web3j.utils.Numeric;

@Service
public class CertificateChainService {
  private final CertificationJdbcRepository repo;private final PermissionService permissions;private final ChainReceiptVerifier verifier;
  public CertificateChainService(CertificationJdbcRepository repo,PermissionService permissions,ChainReceiptVerifier verifier){this.repo=repo;this.permissions=permissions;this.verifier=verifier;}
  public List<Map<String,Object>> queue(AuthenticatedActor actor){permissions.requireAdmin(actor);return repo.certificateQueue();}
  public Map<String,Object> signingPayload(AuthenticatedActor actor,UUID operationId){Map<String,Object> op=repo.operation(operationId);permissions.requireCoursePermission(actor,(UUID)repo.programCourseForCertificate((UUID)op.get("certificate_id")),CoursePermission.ISSUE_CERTIFICATES);if(!"QUEUED".equals(op.get("status"))&&!("FAILED".equals(op.get("status"))))throw BusinessException.conflict("CHAIN_OPERATION_NOT_QUEUED","Only queued or failed operations can be signed");Map<String,Object> response=new LinkedHashMap<>();response.put("chainId",op.get("chain_id"));response.put("to",op.get("contract_address"));response.put("from",op.get("issuer_wallet_address"));response.put("transactionHash",op.get("transaction_hash"));response.put("value","0x0");String credential=String.valueOf(op.get("credential_id"));String credentialKey=Hash.sha3String(credential);response.put("credentialKey",credentialKey);response.put("credentialDigest","0x"+op.get("credential_hash"));response.put("tokenId",op.get("token_id"));
    if("ISSUE".equals(op.get("operation_type"))){String learner=String.valueOf(op.get("learner_wallet_address"));String uri=String.valueOf(op.get("metadata_uri"));if(op.get("learner_wallet_address")==null||op.get("metadata_uri")==null)throw BusinessException.conflict("CHAIN_OPERATION_DATA_INCOMPLETE","Learner wallet or certificate metadata is missing");response.put("function","issue");response.put("signature","issue(address,bytes32,bytes32,string)");response.put("arguments",List.of(learner,credentialKey,"0x"+op.get("credential_hash"),uri));response.put("data",encode(new Function("issue",List.of(new Address(learner),bytes32(credentialKey),bytes32("0x"+op.get("credential_hash")),new Utf8String(uri)),List.of(new TypeReference<Uint256>(){}))));}
    else if("REVOKE".equals(op.get("operation_type"))){String reason=String.valueOf(op.get("revoke_reason"));response.put("function","revoke");response.put("signature","revoke(bytes32,string)");response.put("arguments",List.of(credentialKey,reason));response.put("data",encode(new Function("revoke",List.of(bytes32(credentialKey),new Utf8String(reason)),List.of())));}
    else throw BusinessException.conflict("CHAIN_OPERATION_TYPE_UNSUPPORTED","Only ISSUE and REVOKE operations can be signed");
    return response;
  }
  @Transactional public void submit(AuthenticatedActor actor,UUID operationId,Map<String,Object> body){Map<String,Object> op=repo.operation(operationId);permissions.requireCoursePermission(actor,(UUID)repo.programCourseForCertificate((UUID)op.get("certificate_id")),CoursePermission.ISSUE_CERTIFICATES);String tx=text(body,"transactionHash",160);if(!tx.matches("(?i)0x[0-9a-f]{64}"))throw BusinessException.badRequest("INVALID_TX_HASH","Transaction hash must be a 32-byte hex value");if(body.get("tokenId")!=null&&!String.valueOf(body.get("tokenId")).equals(String.valueOf(op.get("token_id"))))throw BusinessException.badRequest("TOKEN_ID_MISMATCH","Token ID must match the queued certificate operation");if(repo.submitted(operationId,tx,null)!=1)throw BusinessException.conflict("CHAIN_OPERATION_NOT_SUBMITTABLE","Chain operation is not queued or retryable");}
  @Transactional public void confirm(AuthenticatedActor actor,UUID operationId){permissions.requireAdmin(actor);Map<String,Object> op=repo.operation(operationId);String key=Hash.sha3String(String.valueOf(op.get("credential_id")));verifier.requireCertificateEvent(String.valueOf(op.get("transaction_hash")),String.valueOf(op.get("contract_address")),String.valueOf(op.get("issuer_wallet_address")),String.valueOf(op.get("operation_type")),key,"0x"+op.get("credential_hash"),String.valueOf(op.get("chain_id")),String.valueOf(op.get("token_id")),String.valueOf(op.get("learner_wallet_address")));if(repo.confirm(operationId,op)!=1)throw BusinessException.conflict("CHAIN_OPERATION_NOT_CONFIRMABLE","Chain operation is not awaiting confirmation");}
  @Transactional public void retryReverted(AuthenticatedActor actor,UUID operationId){permissions.requireAdmin(actor);Map<String,Object> op=repo.operation(operationId);if(!"SUBMITTED".equals(op.get("status")))throw BusinessException.conflict("CHAIN_OPERATION_NOT_SUBMITTED","Only a submitted operation can be retried after a chain revert");verifier.requireRevertedTransaction(String.valueOf(op.get("transaction_hash")),String.valueOf(op.get("contract_address")),String.valueOf(op.get("issuer_wallet_address")),String.valueOf(op.get("chain_id")));repo.failed(operationId,"Previous transaction reverted; retry allowed after receipt verification");}
  private String text(Map<String,Object>b,String key,int max){Object v=b.get(key);if(v==null||String.valueOf(v).isBlank()||String.valueOf(v).length()>max)throw BusinessException.badRequest("INVALID_"+key.toUpperCase(),key+" is required");return String.valueOf(v).trim();}
  private Bytes32 bytes32(String value){byte[] bytes=Numeric.hexStringToByteArray(value);if(bytes.length!=32)throw BusinessException.conflict("CHAIN_OPERATION_DATA_INVALID","A certificate chain value is not bytes32");return new Bytes32(bytes);}
  private String encode(Function function){return FunctionEncoder.encode(function);}
}

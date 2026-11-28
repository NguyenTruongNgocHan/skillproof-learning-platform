package com.skillproof.backend.operations.application;

import com.skillproof.backend.common.domain.BusinessException;
import com.skillproof.backend.identity.domain.AuthenticatedActor;
import com.skillproof.backend.identity.domain.UserRole;
import com.skillproof.backend.operations.infrastructure.ReconciliationJdbcRepository;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Administrative access and resolution of payment, chain, and object-store discrepancies. */
@Service
public class ReconciliationService {
  private static final Set<String> PROVIDERS=Set.of("PAYMENT","BLOCKCHAIN","OBJECT_STORAGE");
  private static final Set<String> STATUSES=Set.of("OPEN","MATCHED","MISMATCH","RESOLVED");
  private final ReconciliationJdbcRepository repository;

  public ReconciliationService(ReconciliationJdbcRepository repository) { this.repository=repository; }

  @Transactional(readOnly=true)
  public List<Map<String,Object>> search(AuthenticatedActor actor,String provider,String status,int limit,int offset) {
    requireAdmin(actor);
    String p=optionalEnum(provider,PROVIDERS,"provider");
    String s=optionalEnum(status,STATUSES,"status");
    return repository.search(p,s,Math.min(200,Math.max(1,limit)),Math.max(0,offset));
  }

  @Transactional
  public void resolve(AuthenticatedActor actor,UUID eventId,String resolution) {
    requireAdmin(actor);
    if(resolution==null||resolution.isBlank()||resolution.trim().length()>2000)throw BusinessException.badRequest("INVALID_RECONCILIATION_RESOLUTION","Resolution is required and limited to 2000 characters");
    if(!repository.exists(eventId))throw BusinessException.notFound("RECONCILIATION_EVENT_NOT_FOUND","Reconciliation event was not found");
    if(repository.resolve(eventId,resolution.trim())!=1)throw BusinessException.conflict("RECONCILIATION_EVENT_CLOSED","Only open or mismatched events can be resolved");
  }

  private String optionalEnum(String raw,Set<String> accepted,String field) {
    if(raw==null||raw.isBlank())return null;
    String value=raw.trim().toUpperCase(java.util.Locale.ROOT);
    if(!accepted.contains(value))throw BusinessException.badRequest("INVALID_"+field.toUpperCase(),"Unsupported "+field);
    return value;
  }

  private void requireAdmin(AuthenticatedActor actor) {
    if(actor==null||actor.role()!=UserRole.ADMIN)throw BusinessException.forbidden("ADMIN_REQUIRED","Administrator permission is required");
  }
}

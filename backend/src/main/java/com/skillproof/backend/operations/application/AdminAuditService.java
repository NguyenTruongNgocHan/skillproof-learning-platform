package com.skillproof.backend.operations.application;

import com.skillproof.backend.common.domain.BusinessException;
import com.skillproof.backend.identity.domain.AuthenticatedActor;
import com.skillproof.backend.operations.infrastructure.AdminAuditJdbcRepository;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Validated administrative audit search. Audit rows are never modified through this service. */
@Service
public class AdminAuditService {
  private final AdminAuditJdbcRepository repository;

  public AdminAuditService(AdminAuditJdbcRepository repository) {
    this.repository = repository;
  }

  @Transactional(readOnly = true)
  public List<Map<String,Object>> search(AuthenticatedActor actor,UUID userId,String eventType,String outcome,
      String subject,Instant from,Instant to,int limit,int offset) {
    requireAdmin(actor);
    if(from!=null&&to!=null&&!from.isBefore(to))throw BusinessException.badRequest("INVALID_AUDIT_TIME_RANGE","from must be earlier than to");
    String event=normalize(eventType,"eventType",80);
    String result=normalize(outcome,"outcome",20);
    String query=normalize(subject,"subject",320);
    if(result!=null&&!java.util.Set.of("SUCCESS","FAILURE","DENIED","ERROR").contains(result))throw BusinessException.badRequest("INVALID_AUDIT_OUTCOME","Unsupported audit outcome");
    return repository.search(userId,event,result,query,from,to,Math.min(200,Math.max(1,limit)),Math.max(0,offset));
  }

  private String normalize(String value,String name,int max) {
    if(value==null||value.isBlank())return null;
    String normalized=value.trim();
    if(normalized.length()>max)throw BusinessException.badRequest("INVALID_"+name.toUpperCase(),name+" is too long");
    return normalized;
  }

  private void requireAdmin(AuthenticatedActor actor) {
    if(actor==null||actor.role()!=com.skillproof.backend.identity.domain.UserRole.ADMIN)throw BusinessException.forbidden("ADMIN_REQUIRED","Administrator permission is required");
  }
}

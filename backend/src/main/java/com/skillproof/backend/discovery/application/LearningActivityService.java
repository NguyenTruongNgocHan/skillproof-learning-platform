package com.skillproof.backend.discovery.application;

import com.skillproof.backend.common.domain.BusinessException;
import com.skillproof.backend.discovery.infrastructure.LearningActivityJdbcRepository;
import com.skillproof.backend.identity.domain.AuthenticatedActor;
import com.skillproof.backend.identity.domain.UserRole;
import com.skillproof.backend.identity.application.LearningAccountPolicy;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class LearningActivityService {
  private static final Set<String> TARGETS=Set.of("LESSON","RESOURCE","QUIZ","ASSIGNMENT","ASSESSMENT");
  private final LearningActivityJdbcRepository repo;
  public LearningActivityService(LearningActivityJdbcRepository repo){this.repo=repo;}
  @Transactional(readOnly=true) public java.util.List<Map<String,Object>> history(AuthenticatedActor actor){requireLearner(actor);return repo.history(actor.userId());}
  @Transactional public UUID start(AuthenticatedActor actor,UUID enrollment,String targetType,UUID targetId,UUID eventId){
    requireLearner(actor);String type=targetType==null?"":targetType.toUpperCase(java.util.Locale.ROOT);
    if(!TARGETS.contains(type))throw BusinessException.badRequest("INVALID_ACTIVITY_TARGET","Unsupported learning target type");
    if(!repo.validTarget(actor.userId(),enrollment,type,targetId))throw BusinessException.forbidden("ACTIVITY_TARGET_NOT_IN_ENROLLMENT","Target is not available in this active enrollment");
    try{return repo.start(actor.userId(),enrollment,type,targetId,eventId);}catch(org.springframework.dao.DataIntegrityViolationException e){throw BusinessException.conflict("ACTIVE_ACTIVITY_EXISTS","This enrollment already has an active learning session");}
  }
  @Transactional public int heartbeat(AuthenticatedActor actor,UUID session,UUID event){
    requireLearner(actor);if(repo.hasEvent(session,event))return 0;
    Map<String,Object> current=repo.session(session,actor.userId());
    if(!"ACTIVE".equals(current.get("status")))throw BusinessException.conflict("ACTIVITY_SESSION_NOT_ACTIVE","Only active sessions accept heartbeats");
    return repo.heartbeat(session,actor.userId(),event,current);
  }
  @Transactional public void transition(AuthenticatedActor actor,UUID session,UUID event,String action){
    requireLearner(actor);if(repo.hasEvent(session,event))return;Map<String,Object> current=repo.session(session,actor.userId());
    String normalized=action==null?"":action.toUpperCase(java.util.Locale.ROOT);
    if(!Set.of("PAUSE","RESUME","COMPLETE").contains(normalized))throw BusinessException.badRequest("INVALID_ACTIVITY_ACTION","Action must be PAUSE, RESUME or COMPLETE");
    String status=String.valueOf(current.get("status"));
    if(("PAUSE".equals(normalized)&&!"ACTIVE".equals(status))||("RESUME".equals(normalized)&&!"PAUSED".equals(status))||("COMPLETE".equals(normalized)&&!Set.of("ACTIVE","PAUSED").contains(status)))throw BusinessException.conflict("ACTIVITY_STATE_INVALID","Action is not allowed in the current session state");
    if(repo.transition(session,actor.userId(),event,normalized)!=1)throw BusinessException.conflict("ACTIVITY_STATE_CHANGED","Session state changed; refresh and retry");
  }
  private void requireLearner(AuthenticatedActor actor){LearningAccountPolicy.requireLearningCapability(actor);}
}

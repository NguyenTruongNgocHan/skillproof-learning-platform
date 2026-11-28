package com.skillproof.backend.discovery.application;

import com.skillproof.backend.common.domain.BusinessException;
import com.skillproof.backend.discovery.infrastructure.DiscoveryJdbcRepository;
import com.skillproof.backend.discovery.infrastructure.AiServiceClient;
import com.skillproof.backend.identity.domain.AuthenticatedActor;
import com.skillproof.backend.identity.domain.UserRole;
import com.skillproof.backend.identity.application.LearningAccountPolicy;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class DiscoveryService {
  private final DiscoveryJdbcRepository repo;
  private final AiServiceClient ai;
  public DiscoveryService(DiscoveryJdbcRepository repo,AiServiceClient ai){this.repo=repo;this.ai=ai;}
  public Map<String,Object> recommendations(AuthenticatedActor actor,int limit,String queryText){
    requireLearner(actor);
    if(queryText!=null&&queryText.length()>200)throw BusinessException.badRequest("QUERY_TOO_LONG","Recommendation keywords may not exceed 200 characters");
    int boundedLimit=Math.max(1,Math.min(limit,30));
    UUID run;
    String modelVersion;
    if(ai.configured()) {
      Map<String,Object> request=repo.recommendationRequest(actor.userId(),queryText,boundedLimit);
      @SuppressWarnings("unchecked") Map<String,Map<String,Object>> candidates=(Map<String,Map<String,Object>>)request.remove("_candidate_rows");
      if(candidates.isEmpty()) {
        run=repo.createRecommendationRun(actor.userId(),boundedLimit,queryText);modelVersion="hybrid-content-fallback-v2";
      } else {
        try {
          Map<String,Object> result=ai.recommend(request);
          request.put("_candidate_rows",candidates);
          run=repo.persistAiRecommendations(actor.userId(),request,result);
          modelVersion=String.valueOf(result.getOrDefault("model_version","skillproof-ai-unknown"));
        } catch(RuntimeException unavailable) {
          request.put("_candidate_rows",candidates);
          run=repo.createRecommendationRun(actor.userId(),boundedLimit,queryText);modelVersion="hybrid-content-fallback-v2";
        }
      }
    } else {
      run=repo.createRecommendationRun(actor.userId(),boundedLimit,queryText);modelVersion="hybrid-content-fallback-v2";
    }
    List<Map<String,Object>> items=repo.recommendations(run,actor.userId());
    List<Map<String,Object>> path=new ArrayList<>(),practice=new ArrayList<>();
    for(Map<String,Object> item:items){if("COURSE".equals(item.get("target_type")))path.add(item);else practice.add(item);}
    return Map.of("runId",run,"modelVersion",modelVersion,"learningPath",path,"practiceResources",practice,"items",items);
  }
  @Transactional public UUID interaction(AuthenticatedActor actor,Map<String,Object> body){
    String kind=text(body.get("targetType")),type=text(body.get("interactionType"));
    if(!Set.of("COURSE","LIBRARY_RESOURCE").contains(kind)||!Set.of("VIEW","SAVE","SHARE","SEARCH_CLICK").contains(type)) throw BusinessException.badRequest("INVALID_DISCOVERY_INTERACTION","Unsupported target or interaction type");
    UUID id;try{id=UUID.fromString(String.valueOf(body.get("targetId")));}catch(Exception e){throw BusinessException.badRequest("INVALID_TARGET_ID","targetId must be a UUID");}
    if(!repo.publishedTarget(kind,id))throw BusinessException.notFound("DISCOVERY_TARGET_NOT_FOUND","Target is not publicly discoverable");
    return repo.interaction(actor.userId(),kind,id,type);
  }
  private String text(Object v){return v==null?"":String.valueOf(v).trim().toUpperCase(java.util.Locale.ROOT);}
  private void requireLearner(AuthenticatedActor actor){LearningAccountPolicy.requireLearningCapability(actor);}
}

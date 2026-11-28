package com.skillproof.backend.discovery.application;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.skillproof.backend.common.application.RequestValues;
import com.skillproof.backend.common.domain.BusinessException;
import com.skillproof.backend.discovery.infrastructure.AiServiceClient;
import com.skillproof.backend.discovery.infrastructure.AssistantJdbcRepository;
import com.skillproof.backend.identity.application.LearningAccountPolicy;
import com.skillproof.backend.identity.domain.AuthenticatedActor;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;

@Service
public class LearningAssistantService {
  private final AssistantJdbcRepository repo;
  private final AiServiceClient ai;
  private final ObjectMapper json;
  public LearningAssistantService(AssistantJdbcRepository repo,AiServiceClient ai,ObjectMapper json){this.repo=repo;this.ai=ai;this.json=json;}

  public UUID createConversation(AuthenticatedActor actor,Map<String,Object> body){
    LearningAccountPolicy.requireLearningCapability(actor);
    String title=RequestValues.optionalText(body,"title",180);
    return repo.create(actor.userId(),title);
  }
  public List<Map<String,Object>> conversations(AuthenticatedActor actor){LearningAccountPolicy.requireLearningCapability(actor);return repo.conversations(actor.userId());}
  public List<Map<String,Object>> messages(AuthenticatedActor actor,UUID conversation){
    LearningAccountPolicy.requireLearningCapability(actor);requireOwner(actor,conversation);return repo.messages(conversation,actor.userId());
  }
  public void archive(AuthenticatedActor actor,UUID conversation){
    LearningAccountPolicy.requireLearningCapability(actor);
    if(repo.archive(conversation,actor.userId())!=1)throw BusinessException.notFound("ASSISTANT_CONVERSATION_NOT_FOUND","Active assistant conversation was not found");
  }

  public Map<String,Object> send(AuthenticatedActor actor,UUID conversation,Map<String,Object> body){
    LearningAccountPolicy.requireLearningCapability(actor);requireOwner(actor,conversation);
    String content=RequestValues.requiredText(body,"content",4000);
    repo.append(conversation,actor.userId(),"USER",content,null,List.of());
    List<Map<String,Object>> history=repo.recentMessages(conversation,actor.userId(),8);
    List<Map<String,Object>> context=new ArrayList<>();
    for(Map<String,Object> row:repo.publicKnowledge(content,8))context.add(contextDocument(row));
    try {
      String personal=json.writeValueAsString(repo.ownLearningSummary(actor.userId()));
      context.add(Map.of("id","private:my-learning-summary","title","Your learning summary","content",personal));
    } catch(JsonProcessingException e){throw new IllegalStateException("Could not prepare learner-owned context",e);}

    String answer;String model;List<?> sources;
    if(ai.configured()) {
      try {
        Map<String,Object> request=new LinkedHashMap<>();request.put("conversation_id",conversation.toString());
        request.put("learner_id",actor.userId().toString());request.put("messages",history);request.put("context_documents",context);
        Map<String,Object> response=ai.chat(request);
        answer=String.valueOf(response.getOrDefault("answer","" )).trim();
        if(answer.isBlank()||answer.length()>12000)throw new IllegalStateException("AI service returned an invalid response");
        model=String.valueOf(response.getOrDefault("model","ollama"));
        Object sourceRows=response.get("sources");sources=sourceRows instanceof List<?> list?list:List.of();
      } catch(RuntimeException unavailable) {
        answer="Local AI assistant is unavailable. Your message has been saved; try again after the local Ollama service is running.";
        model="local-ai-unavailable";sources=List.of();
      }
    } else {
      answer="Local AI assistant is not configured. Your message has been saved; start the AI service and local Ollama model to continue.";
      model="local-ai-not-configured";sources=List.of();
    }
    UUID assistantMessage=repo.append(conversation,actor.userId(),"ASSISTANT",answer,model,sources);
    Map<String,Object> result=new LinkedHashMap<>();result.put("messageId",assistantMessage);result.put("answer",answer);result.put("model",model);result.put("sources",sources);
    return result;
  }

  private Map<String,Object> contextDocument(Map<String,Object> row){
    Map<String,Object> doc=new LinkedHashMap<>();doc.put("id",row.get("id"));doc.put("title",row.get("title"));
    doc.put("content",row.get("content"));if(row.get("url")!=null)doc.put("url",row.get("url"));return doc;
  }
  private void requireOwner(AuthenticatedActor actor,UUID conversation){
    if(!repo.writable(conversation,actor.userId()))throw BusinessException.notFound("ASSISTANT_CONVERSATION_NOT_FOUND","Active assistant conversation was not found");
  }
}

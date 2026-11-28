package com.skillproof.backend.discovery.application;

import com.skillproof.backend.common.application.RequestValues;
import com.skillproof.backend.common.domain.BusinessException;
import com.skillproof.backend.discovery.infrastructure.LearningGoalJdbcRepository;
import com.skillproof.backend.identity.application.LearningAccountPolicy;
import com.skillproof.backend.identity.domain.AuthenticatedActor;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class LearningGoalService {
  private final LearningGoalJdbcRepository repo;
  public LearningGoalService(LearningGoalJdbcRepository repo){this.repo=repo;}
  public List<Map<String,Object>> list(AuthenticatedActor actor){LearningAccountPolicy.requireLearningCapability(actor);return repo.list(actor.userId());}
  @Transactional public UUID create(AuthenticatedActor actor,Map<String,Object> body){
    LearningAccountPolicy.requireLearningCapability(actor);Goal goal=parse(body);
    if(goal.primary)repo.clearPrimary(actor.userId(),null);
    return repo.create(actor.userId(),goal.skill,goal.title,goal.current,goal.target,goal.targetDate,goal.minutes,goal.primary);
  }
  @Transactional public void update(AuthenticatedActor actor,UUID id,Map<String,Object> body){
    LearningAccountPolicy.requireLearningCapability(actor);
    if(!repo.owned(actor.userId(),id))throw BusinessException.notFound("LEARNING_GOAL_NOT_FOUND","Learning goal was not found");
    Goal goal=parse(body);if(goal.primary)repo.clearPrimary(actor.userId(),id);
    if(repo.update(actor.userId(),id,goal.skill,goal.title,goal.current,goal.target,goal.targetDate,goal.minutes,goal.primary,goal.status)!=1)
      throw BusinessException.conflict("LEARNING_GOAL_CHANGED","Learning goal changed; reload and try again");
  }
  @Transactional public void archive(AuthenticatedActor actor,UUID id){LearningAccountPolicy.requireLearningCapability(actor);if(repo.archive(actor.userId(),id)!=1)throw BusinessException.notFound("LEARNING_GOAL_NOT_FOUND","Learning goal was not found");}

  private Goal parse(Map<String,Object> body){
    String title=RequestValues.requiredText(body,"title",160);
    UUID skill=RequestValues.uuid(body,"skillId",false);
    if(skill!=null&&!repo.activeSkill(skill))throw BusinessException.badRequest("SKILL_NOT_AVAILABLE","Select an active skill from the platform catalog");
    BigDecimal current=RequestValues.decimal(body,"currentProficiency",null,BigDecimal.ZERO,BigDecimal.valueOf(100));
    BigDecimal target=RequestValues.decimal(body,"targetProficiency",null,BigDecimal.ZERO,BigDecimal.valueOf(100));
    if(current!=null&&target!=null&&target.compareTo(current)<0)throw BusinessException.badRequest("TARGET_BELOW_CURRENT","Target proficiency must be at least the current proficiency");
    LocalDate date=null;Object rawDate=body.get("targetDate");if(rawDate!=null&&!String.valueOf(rawDate).isBlank())try{date=LocalDate.parse(String.valueOf(rawDate));}catch(Exception e){throw BusinessException.badRequest("INVALID_TARGET_DATE","targetDate must use YYYY-MM-DD");}
    Integer minutes=body.get("weeklyGoalMinutes")==null?null:(int)RequestValues.longValue(body,"weeklyGoalMinutes",0,0,10080);
    String status=String.valueOf(body.getOrDefault("status","ACTIVE")).toUpperCase(java.util.Locale.ROOT);
    if(!List.of("ACTIVE","PAUSED","COMPLETED").contains(status))throw BusinessException.badRequest("INVALID_GOAL_STATUS","Unsupported learning goal status");
    boolean primary=RequestValues.bool(body,"isPrimary",false)&&"ACTIVE".equals(status);
    return new Goal(skill,title,current,target,date,minutes,primary,status);
  }
  private record Goal(UUID skill,String title,BigDecimal current,BigDecimal target,LocalDate targetDate,Integer minutes,boolean primary,String status){}
}

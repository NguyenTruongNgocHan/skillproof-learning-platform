package com.skillproof.backend.discovery.infrastructure;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class LearningGoalJdbcRepository {
  private final JdbcTemplate db;
  public LearningGoalJdbcRepository(JdbcTemplate db){this.db=db;}
  public List<Map<String,Object>> list(UUID user){return db.queryForList("select g.*,s.name skill_name,s.code skill_code from learner_learning_goal g left join skill s on s.id=g.skill_id where g.user_id=? and g.status<>'ARCHIVED' order by g.is_primary desc,g.created_at desc",user);}
  public void clearPrimary(UUID user,UUID except){db.update("update learner_learning_goal set is_primary=false where user_id=? and status='ACTIVE' and is_primary and (?::uuid is null or id<>?)",user,except,except);}
  public UUID create(UUID user,UUID skill,String title,BigDecimal current,BigDecimal target,LocalDate date,Integer minutes,boolean primary){return db.queryForObject("insert into learner_learning_goal(user_id,skill_id,title,current_proficiency,target_proficiency,target_date,weekly_goal_minutes,is_primary) values(?,?,?,?,?,?,?,?) returning id",UUID.class,user,skill,title,current,target,date,minutes,primary);}
  public int update(UUID user,UUID id,UUID skill,String title,BigDecimal current,BigDecimal target,LocalDate date,Integer minutes,boolean primary,String status){return db.update("update learner_learning_goal set skill_id=?,title=?,current_proficiency=?,target_proficiency=?,target_date=?,weekly_goal_minutes=?,is_primary=?,status=? where id=? and user_id=? and status<>'ARCHIVED'",skill,title,current,target,date,minutes,primary,status,id,user);}
  public int archive(UUID user,UUID id){return db.update("update learner_learning_goal set status='ARCHIVED',is_primary=false where id=? and user_id=? and status<>'ARCHIVED'",id,user);}
  public boolean activeSkill(UUID skill){return Boolean.TRUE.equals(db.queryForObject("select exists(select 1 from skill where id=? and active=true)",Boolean.class,skill));}
  public boolean owned(UUID user,UUID id){return Boolean.TRUE.equals(db.queryForObject("select exists(select 1 from learner_learning_goal where id=? and user_id=? and status<>'ARCHIVED')",Boolean.class,id,user));}
}

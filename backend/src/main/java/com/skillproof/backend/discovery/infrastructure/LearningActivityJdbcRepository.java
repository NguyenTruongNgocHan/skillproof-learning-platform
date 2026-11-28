package com.skillproof.backend.discovery.infrastructure;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class LearningActivityJdbcRepository {
  private final JdbcTemplate db;
  public LearningActivityJdbcRepository(JdbcTemplate db){this.db=db;}
  public boolean validTarget(UUID learner,UUID enrollment,String type,UUID target){
    String sql=switch(type){
      case "LESSON" -> "select exists(select 1 from enrollment e join course_module m on m.course_version_id=e.course_version_id join course_lesson l on l.module_id=m.id where e.id=? and e.learner_id=? and e.status='ACTIVE' and (e.learning_deadline_at is null or e.learning_deadline_at>now()) and l.id=?)";
      case "RESOURCE" -> "select exists(select 1 from enrollment e join course_module m on m.course_version_id=e.course_version_id join course_lesson l on l.module_id=m.id join course_lesson_resource lr on lr.lesson_id=l.id where e.id=? and e.learner_id=? and e.status='ACTIVE' and (e.learning_deadline_at is null or e.learning_deadline_at>now()) and lr.library_resource_id=?)";
      case "QUIZ" -> "select exists(select 1 from enrollment e join course_module m on m.course_version_id=e.course_version_id join course_lesson l on l.module_id=m.id join lesson_quiz q on q.lesson_id=l.id where e.id=? and e.learner_id=? and e.status='ACTIVE' and (e.learning_deadline_at is null or e.learning_deadline_at>now()) and q.id=?)";
      case "ASSIGNMENT" -> "select exists(select 1 from enrollment e join assignment a on a.course_version_id=e.course_version_id where e.id=? and e.learner_id=? and e.status='ACTIVE' and (e.learning_deadline_at is null or e.learning_deadline_at>now()) and a.id=?)";
      case "ASSESSMENT" -> "select exists(select 1 from enrollment e join assessment a on a.course_version_id=e.course_version_id where e.id=? and e.learner_id=? and e.status='ACTIVE' and (e.learning_deadline_at is null or e.learning_deadline_at>now()) and a.id=?)";
      default -> "select false";
    };
    return Boolean.TRUE.equals(db.queryForObject(sql,Boolean.class,enrollment,learner,target));
  }
  public UUID start(UUID learner,UUID enrollment,String type,UUID target,UUID eventId){UUID id=db.queryForObject("insert into learning_activity_session(learner_id,enrollment_id,target_type,target_id) values(?,?,?,?) returning id",UUID.class,learner,enrollment,type,target);db.update("insert into learning_activity_event(session_id,client_event_id,event_type) values(?,?,'STARTED')",id,eventId);return id;}
  public java.util.List<Map<String,Object>> history(UUID learner){return db.queryForList("select id,enrollment_id,target_type,target_id,status,started_at,last_heartbeat_at,ended_at,credited_seconds from learning_activity_session where learner_id=? order by started_at desc limit 200",learner);}
  public Map<String,Object> session(UUID id,UUID learner){return db.queryForMap("select * from learning_activity_session where id=? and learner_id=? for update",id,learner);}
  public boolean hasEvent(UUID session,UUID event){return Boolean.TRUE.equals(db.queryForObject("select exists(select 1 from learning_activity_event where session_id=? and client_event_id=?)",Boolean.class,session,event));}
  public int heartbeat(UUID session,UUID learner,UUID event,Map<String,Object> current){
    Instant last=instant(current.get("last_heartbeat_at")),now=Instant.now();
    int credited=(int)Math.max(0,Math.min(120,Duration.between(last,now).getSeconds()));
    int changed=db.update("update learning_activity_session set credited_seconds=credited_seconds+?,last_heartbeat_at=now() where id=? and learner_id=? and status='ACTIVE'",credited,session,learner);
    if(changed==1)db.update("insert into learning_activity_event(session_id,client_event_id,event_type,credited_seconds) values(?,?,'HEARTBEAT',?)",session,event,credited);
    return credited;
  }
  public int transition(UUID session,UUID learner,UUID event,String action){
    String next=switch(action){case "PAUSE"->"PAUSED";case "RESUME"->"ACTIVE";case "COMPLETE"->"COMPLETED";default->throw new IllegalArgumentException("invalid action");};
    if("RESUME".equals(action)){int n=db.update("update learning_activity_session set status='ACTIVE',last_heartbeat_at=now() where id=? and learner_id=? and status='PAUSED'",session,learner);if(n==1)db.update("insert into learning_activity_event(session_id,client_event_id,event_type) values(?,?,'RESUMED')",session,event);return n;}
    int n=db.update("update learning_activity_session set status=?,ended_at=case when ?='COMPLETED' then now() else ended_at end where id=? and learner_id=? and status='ACTIVE'",next,next,session,learner);
    if(n==1)db.update("insert into learning_activity_event(session_id,client_event_id,event_type) values(?,?,?)",session,event,"PAUSE".equals(action)?"PAUSED":"COMPLETED");return n;
  }
  private Instant instant(Object value){if(value instanceof java.sql.Timestamp t)return t.toInstant();if(value instanceof java.time.OffsetDateTime o)return o.toInstant();if(value instanceof Instant i)return i;throw new IllegalStateException("Unexpected database timestamp");}
}

package com.skillproof.backend.discovery.infrastructure;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class AssistantJdbcRepository {
  private final JdbcTemplate db;
  private final ObjectMapper json;
  public AssistantJdbcRepository(JdbcTemplate db,ObjectMapper json){this.db=db;this.json=json;}

  public UUID create(UUID user,String title){return db.queryForObject("insert into assistant_conversation(user_id,title) values(?,?) returning id",UUID.class,user,title);}
  public List<Map<String,Object>> conversations(UUID user){return db.queryForList("select id,title,status,created_at,updated_at,(select content from assistant_message m where m.conversation_id=c.id order by sequence_no desc limit 1) last_message from assistant_conversation c where user_id=? and status<>'DELETED' order by updated_at desc",user);}
  public boolean writable(UUID conversation,UUID user){return Boolean.TRUE.equals(db.queryForObject("select exists(select 1 from assistant_conversation where id=? and user_id=? and status='ACTIVE')",Boolean.class,conversation,user));}
  public List<Map<String,Object>> messages(UUID conversation,UUID user){return db.queryForList("select m.id,m.sequence_no,m.role,m.content,m.model_version,m.source_snapshot,m.created_at from assistant_message m join assistant_conversation c on c.id=m.conversation_id where c.id=? and c.user_id=? and c.status<>'DELETED' order by m.sequence_no",conversation,user);}
  public List<Map<String,Object>> recentMessages(UUID conversation,UUID user,int limit){return db.queryForList("select role,content from (select sequence_no,lower(role) role,content from assistant_message m join assistant_conversation c on c.id=m.conversation_id where c.id=? and c.user_id=? and c.status='ACTIVE' order by sequence_no desc limit ?) recent order by sequence_no",conversation,user,limit);}
  @Transactional public UUID append(UUID conversation,UUID user,String role,String content,String model,Object sources){
    db.queryForObject("select id from assistant_conversation where id=? and user_id=? and status='ACTIVE' for update",UUID.class,conversation,user);
    Integer sequence=db.queryForObject("select coalesce(max(sequence_no),0)+1 from assistant_message where conversation_id=?",Integer.class,conversation);
    return db.queryForObject("insert into assistant_message(conversation_id,sequence_no,role,content,model_version,source_snapshot) values(?,?,?,?,?,?::jsonb) returning id",UUID.class,conversation,sequence,role,content,model,writeJson(sources));
  }
  public int archive(UUID conversation,UUID user){return db.update("update assistant_conversation set status='ARCHIVED',updated_at=now() where id=? and user_id=? and status='ACTIVE'",conversation,user);}

  /** Only public course and library content is eligible as retrieval context. */
  public List<Map<String,Object>> publicKnowledge(String query,int limit){
    String term=query==null?"":query.trim();
    return db.queryForList("""
      (select ('course:'||c.id::text) id,v.title,concat_ws(E'\\n\\n',v.summary,v.description,
        coalesce((select string_agg(s.name,', ') from course_version_skill cvs join skill s on s.id=cvs.skill_id where cvs.course_version_id=v.id),'')) content,
        '/catalog/'||c.id::text url,0 priority
       from course_version v join course c on c.id=v.course_id
       where v.status='PUBLISHED' and c.status='PUBLISHED' and (?='' or v.title ilike '%'||?||'%' or coalesce(v.summary,'') ilike '%'||?||'%' or coalesce(v.description,'') ilike '%'||?||'%'))
      union all
      (select ('library:'||r.id::text) id,r.title,concat_ws(E'\\n\\n',r.description,r.body) content,
        null::text url,1 priority from library_resource r where r.status='PUBLISHED' and r.visibility='PUBLIC'
        and r.resource_type<>'COURSE' and (?='' or r.title ilike '%'||?||'%' or coalesce(r.description,'') ilike '%'||?||'%'))
      order by priority,title limit ?
      """,term,term,term,term,term,term,term,limit);
  }

  /** The caller supplies only the authenticated learner ID; this query never joins another learner's data. */
  public Map<String,Object> ownLearningSummary(UUID user){
    List<Map<String,Object>> goals=db.queryForList("select title,current_proficiency,target_proficiency,target_date,weekly_goal_minutes from learner_learning_goal where user_id=? and status='ACTIVE' order by is_primary desc,created_at desc limit 20",user);
    List<Map<String,Object>> courses=db.queryForList("""
      select e.id enrollment_id,v.title,e.status,e.enrolled_at,e.learning_deadline_at,e.certification_deadline_at,
        coalesce((select round(100.0*count(lp.lesson_id) filter(where lp.status='COMPLETED' and l.required_for_completion)/nullif(count(l.id) filter(where l.required_for_completion),0),2)
          from course_module m join course_lesson l on l.module_id=m.id left join lesson_progress lp on lp.lesson_id=l.id and lp.enrollment_id=e.id where m.course_version_id=e.course_version_id),0) progress_percent
      from enrollment e join course_version v on v.id=e.course_version_id where e.learner_id=? and e.status in('ACTIVE','SUSPENDED') order by e.enrolled_at desc limit 20
      """,user);
    return Map.of("learningGoals",goals,"activeCourses",courses);
  }
  private String writeJson(Object value){try{return json.writeValueAsString(value);}catch(JsonProcessingException e){throw new IllegalStateException("Could not serialize assistant source snapshot",e);}}
}

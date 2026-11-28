package com.skillproof.backend.discovery.infrastructure;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class TalentJdbcRepository {
  private final JdbcTemplate jdbc;

  public TalentJdbcRepository(JdbcTemplate jdbc) { this.jdbc = jdbc; }

  public Map<String, Object> ownProfile(UUID userId) {
    jdbc.update("insert into talent_profile(user_id) values(?) on conflict(user_id) do nothing", userId);
    jdbc.update("insert into talent_privacy_setting(user_id) values(?) on conflict(user_id) do nothing", userId);
    return jdbc.queryForMap("select u.id user_id,u.display_name,u.headline,u.bio,p.visibility,p.summary,"
        + "s.show_courses,s.show_skills,s.show_certificates,s.show_battle,s.allow_organization_contact "
        + "from user_account u join talent_profile p on p.user_id=u.id join talent_privacy_setting s on s.user_id=u.id where u.id=?", userId);
  }

  public void saveProfile(UUID userId, String headline, String bio, String visibility, String summary,
      boolean showCourses, boolean showSkills, boolean showCertificates, boolean showBattle,
      boolean allowOrganizationContact) {
    jdbc.update("update user_account set headline=?,bio=? where id=?", headline, bio, userId);
    jdbc.update("insert into talent_profile(user_id,visibility,summary) values(?,?,?) "
        + "on conflict(user_id) do update set visibility=excluded.visibility,summary=excluded.summary,updated_at=now()",
        userId, visibility, summary);
    jdbc.update("insert into talent_privacy_setting(user_id,show_courses,show_skills,show_certificates,show_battle,allow_organization_contact) "
        + "values(?,?,?,?,?,?) on conflict(user_id) do update set show_courses=excluded.show_courses,"
        + "show_skills=excluded.show_skills,show_certificates=excluded.show_certificates,show_battle=excluded.show_battle,"
        + "allow_organization_contact=excluded.allow_organization_contact,updated_at=now()",
        userId, showCourses, showSkills, showCertificates, showBattle, allowOrganizationContact);
  }

  public boolean activeSkill(UUID skillId) {
    return Boolean.TRUE.equals(jdbc.queryForObject("select exists(select 1 from skill where id=? and active)", Boolean.class, skillId));
  }
  public void replaceSkills(UUID userId, List<SkillInput> skills) {
    jdbc.update("delete from talent_skill where profile_id=(select id from talent_profile where user_id=?)", userId);
    for (SkillInput skill : skills) jdbc.update("insert into talent_skill(profile_id,skill_id,proficiency) "
        + "select id,?,? from talent_profile where user_id=?", skill.skillId(), skill.proficiency(), userId);
  }
  public List<Map<String, Object>> ownSkills(UUID userId) {
    return jdbc.queryForList("select s.id,s.name,ts.proficiency from talent_skill ts join talent_profile p on p.id=ts.profile_id "
        + "join skill s on s.id=ts.skill_id where p.user_id=? order by s.name", userId);
  }
  public UUID addExperience(UUID userId, Map<String, Object> b) {
    return jdbc.queryForObject("insert into talent_experience(profile_id,title,organization_name,started_on,ended_on,description) "
        + "select id,?,?,?::date,?::date,? from talent_profile where user_id=? returning id",
        UUID.class, b.get("title"), b.get("organizationName"), b.get("startedOn"), b.get("endedOn"), b.get("description"), userId);
  }
  public UUID addEducation(UUID userId, Map<String, Object> b) {
    return jdbc.queryForObject("insert into talent_education(profile_id,institution,qualification,started_on,ended_on) "
        + "select id,?,?,?::date,?::date from talent_profile where user_id=? returning id",
        UUID.class, b.get("institution"), b.get("qualification"), b.get("startedOn"), b.get("endedOn"), userId);
  }
  public List<Map<String, Object>> ownExperiences(UUID userId) {
    return jdbc.queryForList("select e.* from talent_experience e join talent_profile p on p.id=e.profile_id where p.user_id=? order by e.started_on desc nulls last", userId);
  }
  public List<Map<String, Object>> ownEducation(UUID userId) {
    return jdbc.queryForList("select e.* from talent_education e join talent_profile p on p.id=e.profile_id where p.user_id=? order by e.started_on desc nulls last", userId);
  }
  public int deleteExperience(UUID userId, UUID id) {
    return jdbc.update("delete from talent_experience e using talent_profile p where e.profile_id=p.id and p.user_id=? and e.id=?", userId, id);
  }
  public int deleteEducation(UUID userId, UUID id) {
    return jdbc.update("delete from talent_education e using talent_profile p where e.profile_id=p.id and p.user_id=? and e.id=?", userId, id);
  }
  public List<Map<String, Object>> directory(String query, UUID skillId, boolean organizer, int limit, int offset) {
    return jdbc.queryForList("select u.id user_id,u.display_name,u.headline,p.summary,p.visibility,"
        + "ps.show_courses,ps.show_skills,ps.show_certificates,ps.show_battle "
        + "from talent_profile p join user_account u on u.id=p.user_id join talent_privacy_setting ps on ps.user_id=u.id "
        + "where u.status='ACTIVE' and (p.visibility='PUBLIC' or (? and p.visibility='DISCOVERABLE')) "
        + "and (cast(? as text) is null or u.display_name ilike '%'||?||'%' or coalesce(u.headline,'') ilike '%'||?||'%') "
        + "and (cast(? as uuid) is null or (ps.show_skills and exists(select 1 from talent_skill ts where ts.profile_id=p.id and ts.skill_id=?))) "
        + "order by u.display_name limit ? offset ?", organizer, query, query, query, skillId, skillId, limit, offset);
  }
  public List<Map<String, Object>> publicSkills(UUID userId) {
    return jdbc.queryForList("select s.id,s.name,ts.proficiency from talent_profile p join talent_privacy_setting ps on ps.user_id=p.user_id "
        + "join talent_skill ts on ts.profile_id=p.id join skill s on s.id=ts.skill_id "
        + "where p.user_id=? and p.visibility<>'PRIVATE' and ps.show_skills order by s.name", userId);
  }
  public Map<String,Object> publicProfile(UUID userId,boolean organizer){return jdbc.queryForMap("select u.id user_id,u.display_name,u.headline,u.bio,p.summary,ps.show_courses,ps.show_skills,ps.show_certificates,ps.show_battle from talent_profile p join user_account u on u.id=p.user_id join talent_privacy_setting ps on ps.user_id=u.id where p.user_id=? and u.status='ACTIVE' and (p.visibility='PUBLIC' or (? and p.visibility='DISCOVERABLE'))",userId,organizer);}
  public List<Map<String,Object>> publicCourses(UUID userId){return jdbc.queryForList("select distinct course_id,title,relationship from (select c.id course_id,v.title,'AUTHOR'::text relationship from course c join course_version v on v.course_id=c.id and v.status='PUBLISHED' where c.created_by_user_id=? union all select c.id,v.title,'LEARNER'::text relationship from enrollment e join course c on c.id=e.course_id join course_version v on v.id=e.course_version_id where e.learner_id=? and e.status='COMPLETED') x order by title limit 100",userId,userId);}
  public List<Map<String,Object>> publicCertificates(UUID userId){return jdbc.queryForList("select c.id,c.credential_id,c.status,c.issued_at,p.token_id,p.chain_id,p.contract_address from certificate c join certificate_provenance p on p.certificate_id=c.id where c.learner_id=? and c.status='ISSUED' order by c.issued_at desc limit 100",userId);}
  public Map<String,Object> publicBattleSummary(UUID userId){return jdbc.queryForMap("select count(*) total_battles,count(*) filter(where bp.outcome='WIN') wins from battle_participant bp join battle b on b.id=bp.battle_id where bp.user_id=? and b.status='COMPLETED'",userId);}
  public record SkillInput(UUID skillId, String proficiency) {}
}

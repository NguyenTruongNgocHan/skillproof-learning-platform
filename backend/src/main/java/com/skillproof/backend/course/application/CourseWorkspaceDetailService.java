package com.skillproof.backend.course.application;

import static com.skillproof.backend.common.feature.FeatureSupport.*;

import com.skillproof.backend.course.contract.CourseStructureQuery;
import com.skillproof.backend.organization.contract.ScopedAuthorityQuery;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CourseWorkspaceDetailService {
  private final JdbcTemplate db;
  private final ScopedAuthorityQuery rights;
  private final CourseStructureQuery structure;

  public CourseWorkspaceDetailService(
      JdbcTemplate d, ScopedAuthorityQuery r, CourseStructureQuery s) {
    db = d;
    rights = r;
    structure = s;
  }

  public List<Map<String, Object>> directory(UUID actor, UUID org) {
    return db
        .queryForList("select * from course where organization_id=? order by created_at desc", org)
        .stream()
        .filter(c -> rights.allowed(actor, org, "COURSE_VIEW", "COURSE", id(c, "id")))
        .toList();
  }

  public Map<String, Object> detail(UUID actor, UUID version) {
    var v =
        db.queryForMap(
            "select v.*,c.organization_id from course_version v join course c on c.id=v.course_id"
                + " where v.id=?",
            version);
    rights.require(actor, id(v, "organization_id"), "COURSE_VIEW", "COURSE", id(v, "course_id"));
    return Map.of(
        "version",
        v,
        "authorship",
        db.queryForList("select * from course_version_authorship where version_id=?", version),
        "modules",
        db.queryForList(
            "select * from course_module where version_id=? order by position", version),
        "lessons",
        db.queryForList(
            "select l.* from course_lesson l join course_module m on m.id=l.module_id where"
                + " m.version_id=? order by m.position,l.position",
            version),
        "resources",
        db.queryForList(
            "select r.* from course_resource r join course_module m on m.id=r.module_id where"
                + " m.version_id=? order by m.position,r.lesson_id,r.position",
            version),
        "skills",
        db.queryForList("select * from course_skill where version_id=?", version));
  }

  @Transactional
  public void objectives(
      UUID actor, UUID version, UUID module, UUID lesson, String objective, Integer minutes) {
    structure.requireDraftAuthor(actor, version);
    check(objective != null && objective.length() <= 10000, "OBJECTIVE_INVALID");
    if (lesson != null) {
      check(minutes == null || minutes > 0, "DURATION_INVALID");
      check(
          db.update(
                  "update course_lesson l set objective=?,estimated_minutes=? from course_module m"
                      + " where l.id=? and m.id=l.module_id and m.version_id=?",
                  objective,
                  minutes,
                  lesson,
                  version)
              == 1,
          "LESSON_CONTEXT");
    } else
      check(
          db.update(
                  "update course_module set objective=? where id=? and version_id=?",
                  objective,
                  module,
                  version)
              == 1,
          "MODULE_CONTEXT");
  }

  @Transactional
  public void skill(UUID actor, UUID version, UUID skill, double weight) {
    structure.requireDraftAuthor(actor, version);
    check(Double.isFinite(weight) && weight > 0 && weight <= 1, "SKILL_WEIGHT");
    db.update(
        "insert into course_skill values(?,?,?) on conflict(version_id,skill_id) do update set"
            + " weight=excluded.weight",
        version,
        skill,
        weight);
  }
}

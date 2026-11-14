package com.skillproof.backend.certification.application;

import static com.skillproof.backend.common.feature.FeatureSupport.*;

import com.skillproof.backend.organization.contract.ScopedAuthorityQuery;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class CertificateAutomation {
  private final JdbcTemplate db;
  private final EligibilityService eligibility;
  private final CertificateService issue;
  private final ScopedAuthorityQuery rights;
  private final TransactionTemplate tx;
  private final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(getClass());

  public CertificateAutomation(
      JdbcTemplate d,
      EligibilityService e,
      CertificateService i,
      ScopedAuthorityQuery r,
      PlatformTransactionManager t) {
    db = d;
    eligibility = e;
    issue = i;
    rights = r;
    tx = new TransactionTemplate(t);
  }

  @org.springframework.transaction.annotation.Transactional
  public void policy(UUID actor, UUID program, String mode, Integer days, UUID template) {
    var p =
        db.queryForMap(
            "select p.*,v.course_id from certification_program p join course_version v on"
                + " v.id=p.course_version_id where p.id=? for update of p",
            program);
    rights.require(
        actor, id(p, "organization_id"), "CERTIFICATE_ISSUE", "COURSE", id(p, "course_id"));
    check(Set.of("AUTO", "MANUAL").contains(mode), "ISSUANCE_MODE");
    check(days == null || days >= 1 && days <= 36500, "VALIDITY_DAYS");
    if (template != null)
      check(
          db.queryForObject(
                  "select count(*) from certificate_template_version where id=? and"
                      + " organization_id=?",
                  Integer.class,
                  template,
                  p.get("organization_id"))
              == 1,
          "TEMPLATE_ORGANIZATION_MISMATCH");
    db.update(
        "insert into"
            + " certificate_program_policy(program_id,issuance_mode,valid_days,authorized_by,template_id,updated_at)"
            + " values(?,?,?,?,?,now()) on conflict(program_id) do update set"
            + " issuance_mode=excluded.issuance_mode,valid_days=excluded.valid_days,authorized_by=excluded.authorized_by,template_id=excluded.template_id,updated_at=now()",
        program,
        mode,
        days,
        actor,
        template);
  }

  @Scheduled(fixedDelayString = "${skillproof.certification.automation-delay-ms:30000}")
  public void tick() {
    db.update(
        "insert into certificate_auto_job(id,program_id,enrollment_id) select"
            + " md5(p.id::text||e.id::text)::uuid,p.id,e.id from certification_program p left join"
            + " certificate_program_policy x on x.program_id=p.id join enrollment e on"
            + " e.version_id=p.course_version_id and e.status='COMPLETED' where p.status='ACTIVE'"
            + " and coalesce(x.issuance_mode,'AUTO')='AUTO' and not exists(select 1 from"
            + " certificate c where c.certification_program_id=p.id and"
            + " c.learner_user_id=e.learner_id) on conflict(program_id,enrollment_id) do nothing");
    for (var row :
        db.queryForList(
            "select id from certificate_auto_job where completed_at is null and"
                + " next_attempt_at<=now() order by next_attempt_at limit 50")) {
      UUID job = id(row, "id");
      try {
        tx.executeWithoutResult(
            t -> {
              var jobs =
                  db.queryForList(
                      "select * from certificate_auto_job where id=? and completed_at is null and"
                          + " next_attempt_at<=now() for update skip locked",
                      job);
              if (jobs.isEmpty()) return;
              var j = jobs.getFirst();
              var p =
                  db.queryForMap(
                      "select p.id,p.created_by_user_id,coalesce(x.issuance_mode,'AUTO')"
                          + " issuance_mode,coalesce(x.authorized_by,p.created_by_user_id) actor_id"
                          + " from certification_program p left join certificate_program_policy x"
                          + " on x.program_id=p.id where p.id=? and p.status='ACTIVE' for update of"
                          + " p",
                      j.get("program_id"));
              if (!"AUTO".equals(p.get("issuance_mode"))) {
                db.update(
                    "update certificate_auto_job set next_attempt_at=now()+interval '5 minutes'"
                        + " where id=?",
                    job);
                return;
              }
              var e =
                  eligibility.evaluate(
                      id(p, "actor_id"), id(j, "program_id"), id(j, "enrollment_id"));
              check(
                  e.status()
                      == com.skillproof.backend.certification.domain.CertificateEligibility.Status
                          .ELIGIBLE,
                  "NOT_ELIGIBLE");
              issue.issue(id(p, "actor_id"), e.id());
              db.update(
                  "update certificate_auto_job set"
                      + " completed_at=now(),attempts=attempts+1,last_error=null where id=?",
                  job);
            });
      } catch (RuntimeException e) {
        db.update(
            "update certificate_auto_job set"
                + " attempts=attempts+1,last_error=?,next_attempt_at=now()+interval '60 seconds'"
                + " where id=? and completed_at is null",
            e.getClass().getSimpleName(),
            job);
        log.warn(
            "Automatic issuance job {} remains pending: {}", job, e.getClass().getSimpleName());
      }
    }
  }
}

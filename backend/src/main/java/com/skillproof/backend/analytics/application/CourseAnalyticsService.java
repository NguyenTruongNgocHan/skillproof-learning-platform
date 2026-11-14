package com.skillproof.backend.analytics.application;

import static com.skillproof.backend.common.feature.FeatureSupport.*;

import com.skillproof.backend.organization.contract.ScopedAuthorityQuery;
import java.time.Instant;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CourseAnalyticsService {
  private final JdbcTemplate db;
  private final ScopedAuthorityQuery rights;

  public CourseAnalyticsService(JdbcTemplate d, ScopedAuthorityQuery r) {
    db = d;
    rights = r;
  }

  @Transactional(readOnly = true)
  public Map<String, Object> read(UUID actor, UUID course, Instant from, Instant to) {
    var c = db.queryForMap("select organization_id from course where id=?", course);
    rights.require(actor, id(c, "organization_id"), "VIEW_ANALYTICS", "COURSE", course);
    check(
        from != null
            && to != null
            && to.isAfter(from)
            && java.time.Duration.between(from, to).toDays() <= 93,
        "ANALYTICS_RANGE");
    return Map.of(
        "courseId",
        course,
        "from",
        from,
        "to",
        to,
        "enrollments",
        db.queryForMap(
            "select count(*) enrolled,count(*) filter(where e.status='COMPLETED') completed from"
                + " enrollment e where e.course_id=? and e.enrolled_at>=? and e.enrolled_at<?",
            course,
            java.sql.Timestamp.from(from),
            java.sql.Timestamp.from(to)),
        "revenue",
        db.queryForMap(
            "select coalesce(sum(p.amount_vnd),0) gross_paid_vnd,count(*) paid_orders from"
                + " payment_order p join course_version v on v.id=p.product_id where v.course_id=?"
                + " and p.product_type in('COURSE','CERTIFICATION') and p.status='PAID' and"
                + " p.settled_at>=? and p.settled_at<?",
            course,
            java.sql.Timestamp.from(from),
            java.sql.Timestamp.from(to)));
  }
}

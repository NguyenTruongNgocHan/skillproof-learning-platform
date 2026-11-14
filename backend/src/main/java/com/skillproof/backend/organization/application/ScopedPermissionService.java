package com.skillproof.backend.organization.application;

import static com.skillproof.backend.common.feature.FeatureSupport.*;

import com.skillproof.backend.identity.contract.IdentityAccessQuery;
import com.skillproof.backend.operations.contract.ActivityJournal;
import com.skillproof.backend.organization.contract.ScopedAuthorityQuery;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ScopedPermissionService implements ScopedAuthorityQuery {
  private final JdbcTemplate db;
  private final IdentityAccessQuery users;
  private final ActivityJournal audit;

  public ScopedPermissionService(
      JdbcTemplate db, IdentityAccessQuery users, ActivityJournal audit) {
    this.db = db;
    this.users = users;
    this.audit = audit;
  }

  public static final Set<String> ACTIONS =
      Set.of(
          "COURSE_VIEW",
          "COURSE_CREATE",
          "COURSE_EDIT",
          "COURSE_PUBLISH",
          "BANK_VIEW",
          "BANK_CREATE",
          "QUESTION_EDIT",
          "QUESTION_KEY_VIEW",
          "QUESTION_REUSE",
          "PRICING_MANAGE",
          "ACCESS_MANAGE",
          "ASSIGNMENT_GRADE",
          "CERTIFICATE_ISSUE",
          "CERTIFICATE_REVOKE",
          "LIBRARY_EDIT",
          "LIBRARY_PUBLISH",
          "VIEW_AUDIT",
          "VIEW_ANALYTICS",
          "TALENT_DISCOVER",
          "TALENT_CONTACT",
          "BATTLE_POOL_MANAGE");

  private String column(String scope) {
    return switch (scope) {
      case "COURSE" -> "course_id";
      case "BANK" -> "bank_id";
      case "LIBRARY" -> "library_id";
      case "ORGANIZATION" -> null;
      default -> throw new IllegalArgumentException("Unknown scope");
    };
  }

  private String legacy(String action) {
    return switch (action) {
      case "PRICING_MANAGE" -> "MANAGE_PRICING";
      case "ASSIGNMENT_GRADE" -> "GRADE_ASSIGNMENTS";
      case "CERTIFICATE_ISSUE", "CERTIFICATE_REVOKE" -> "ISSUE_CERTIFICATES";
      case "VIEW_ANALYTICS" -> "VIEW_ANALYTICS";
      case "VIEW_AUDIT" -> "MANAGE_MEMBERS";
      case "TALENT_DISCOVER", "TALENT_CONTACT", "BATTLE_POOL_MANAGE" -> null;
      default -> "MANAGE_CONTENT";
    };
  }

  public boolean allowed(UUID actor, UUID org, String action, String scope, UUID resource) {
    if (org == null || !ACTIONS.contains(action) || !users.isActiveOrganizer(actor)) return false;
    var rows =
        db.queryForList(
            "select o.owner_user_id from organization o join organization_membership m on"
                + " m.organization_id=o.id where o.id=? and (o.status='APPROVED' or"
                + " ?='CERTIFICATE_REVOKE') and m.user_id=? and m.active",
            org,
            action,
            actor);
    if (rows.isEmpty()) return false;
    String col = column(scope);
    if (col != null && resource == null) return false;
    if (col != null) {
      String table =
          switch (scope) {
            case "COURSE" -> "course";
            case "BANK" -> "question_bank";
            case "LIBRARY" -> "library_resource";
            default -> throw new IllegalArgumentException("Scope");
          };
      if (db.queryForObject(
              "select count(*) from " + table + " where id=? and organization_id=?",
              Integer.class,
              resource,
              org)
          != 1) return false;
    }
    if (actor.equals(rows.getFirst().get("owner_user_id"))) return true;
    // Editing includes reading, but reuse alone never reveals a complete bank or its key.
    if (action.equals("COURSE_VIEW")
        && (allowed(actor, org, "COURSE_EDIT", scope, resource)
            || allowed(actor, org, "COURSE_PUBLISH", scope, resource))) return true;
    if (action.equals("BANK_VIEW")
        && (allowed(actor, org, "QUESTION_EDIT", scope, resource)
            || allowed(actor, org, "QUESTION_KEY_VIEW", scope, resource))) return true;
    // An explicit policy for this action supersedes its legacy broad grant, including all-revoked
    // policy.
    int policies =
        db.queryForObject(
            "select count(*) from organization_permission where organization_id=? and user_id=? and"
                + " action=?",
            Integer.class,
            org,
            actor,
            action);
    if (policies > 0) {
      String filter =
          col == null
              ? "course_id is null and bank_id is null and library_id is null"
              : "((course_id is null and bank_id is null and library_id is null) or " + col + "=?)";
      List<Object> args = new ArrayList<>(List.of(org, actor, action));
      if (col != null) args.add(resource);
      return db.queryForObject(
              "select count(*) from organization_permission where organization_id=? and user_id=?"
                  + " and action=? and active and "
                  + filter,
              Integer.class,
              args.toArray())
          > 0;
    }
    String old = legacy(action);
    return old != null
        && db.queryForObject(
                "select count(*) from organization_authority_grant g join organization_membership m"
                    + " on m.id=g.membership_id where m.organization_id=? and m.user_id=? and"
                    + " m.active and g.active and g.authority=?",
                Integer.class,
                org,
                actor,
                old)
            > 0;
  }

  @Transactional
  public UUID grant(
      UUID actor,
      UUID org,
      UUID member,
      String action,
      String scope,
      UUID resource,
      boolean active) {
    users.lockActiveAccount(actor);
    var row = db.queryForMap("select owner_user_id from organization where id=? for update", org);
    allow(users.isActiveOrganizer(actor) && actor.equals(row.get("owner_user_id")));
    check(!member.equals(actor), "OWNER_RIGHTS_IMPLICIT");
    check(users.isActiveOrganizer(member), "ACTIVE_ORGANIZER_REQUIRED");
    check(ACTIONS.contains(action), "UNKNOWN_ACTION");
    check(
        db.queryForObject(
                "select count(*) from organization_membership where organization_id=? and user_id=?"
                    + " and active",
                Integer.class,
                org,
                member)
            == 1,
        "MEMBER_INACTIVE");
    String col = column(scope);
    check((col == null) == (resource == null), "SCOPE_INVALID");
    if (col != null) {
      boolean valid =
          action.startsWith("QUESTION_")
                  || action.startsWith("BANK_")
                  || action.equals("BATTLE_POOL_MANAGE")
              ? scope.equals("BANK")
              : action.startsWith("LIBRARY_")
                  ? scope.equals("LIBRARY")
                  : action.startsWith("COURSE_")
                          || action.startsWith("CERTIFICATE_")
                          || action.equals("ASSIGNMENT_GRADE")
                      ? scope.equals("COURSE")
                      : !action.startsWith("TALENT_");
      check(valid, "ACTION_SCOPE_MISMATCH");
    }
    check(!action.endsWith("_CREATE") || col == null, "CREATE_REQUIRES_ORGANIZATION_SCOPE");
    UUID id = UUID.randomUUID();
    // First explicit grant switches this action to explicit allow-union policy; legacy fallback
    // stops.

    db.update(
        "insert into"
            + " organization_permission(id,organization_id,user_id,action,course_id,bank_id,library_id,active,granted_by)"
            + " values(?,?,?,?,?,?,?,?,?) on conflict"
            + " (organization_id,user_id,action,(coalesce(course_id,bank_id,library_id,'00000000-0000-0000-0000-000000000000'::uuid)))"
            + " do update set"
            + " active=excluded.active,granted_by=excluded.granted_by,granted_at=now(),revoked_at=case"
            + " when excluded.active then null else now() end",
        id,
        org,
        member,
        action,
        "course_id".equals(col) ? resource : null,
        "bank_id".equals(col) ? resource : null,
        "library_id".equals(col) ? resource : null,
        active,
        actor);
    audit.record(
        actor,
        org,
        "PERMISSION_POLICY_CHANGED",
        member,
        action + ":" + scope + ":" + resource + ":" + active);
    return db.queryForObject(
        "select id from organization_permission where organization_id=? and user_id=? and action=?"
            + " and coalesce(course_id,bank_id,library_id,'00000000-0000-0000-0000-000000000000'::uuid)=?",
        UUID.class,
        org,
        member,
        action,
        resource == null ? new UUID(0, 0) : resource);
  }

  public List<Map<String, Object>> capabilities(UUID actor, UUID org) {
    allow(users.isActiveOrganizer(actor));
    var out = new ArrayList<Map<String, Object>>();
    for (String action : ACTIONS)
      if (allowed(actor, org, action, "ORGANIZATION", null))
        out.add(Map.of("action", action, "scope", "ORGANIZATION", "active", true));
    out.addAll(
        db.queryForList(
            "select action,course_id,bank_id,library_id,active from organization_permission where"
                + " organization_id=? and user_id=?",
            org,
            actor));
    return out;
  }
}

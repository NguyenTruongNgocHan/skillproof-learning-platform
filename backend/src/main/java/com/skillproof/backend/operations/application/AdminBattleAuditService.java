package com.skillproof.backend.operations.application;

import com.skillproof.backend.common.domain.BusinessException;
import com.skillproof.backend.identity.domain.AuthenticatedActor;
import com.skillproof.backend.organization.application.PermissionService;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Read-only battle trace for platform administrators; it never changes match outcomes. */
@Service
public class AdminBattleAuditService {
  private final JdbcTemplate jdbc;
  private final PermissionService permissions;

  public AdminBattleAuditService(JdbcTemplate jdbc, PermissionService permissions) {
    this.jdbc = jdbc;
    this.permissions = permissions;
  }

  @Transactional(readOnly = true)
  public List<Map<String, Object>> recent(AuthenticatedActor actor, String status, int limit,
      int offset) {
    permissions.requireAdmin(actor);
    String normalized = status == null || status.isBlank() ? null : status.trim().toUpperCase();
    if (normalized != null && !List.of("MATCHED", "READY", "COUNTDOWN", "IN_PROGRESS",
        "COMPLETED", "CANCELLED", "EXPIRED").contains(normalized)) {
      throw BusinessException.badRequest("INVALID_BATTLE_STATUS", "Unsupported battle status filter");
    }
    int safeLimit = Math.max(1, Math.min(limit, 100));
    int safeOffset = Math.max(offset, 0);
    return jdbc.queryForList("""
        select b.id,b.mode,b.status,b.skill_id,s.name skill_name,b.created_at,
               b.started_at,b.ended_at,b.ready_deadline_at,b.countdown_started_at,b.state_version,
               count(distinct p.user_id) participant_count,
               coalesce(jsonb_agg(distinct jsonb_build_object(
                 'userId',p.user_id,'displayName',u.display_name,'outcome',p.outcome,
                 'finalScore',p.final_score,'connectionState',p.connection_state,
                 'ratingBefore',r.rating_before,'ratingAfter',r.rating_after,'ratingDelta',r.rating_delta
               )) filter(where p.user_id is not null),'[]'::jsonb)::text participants_json
          from battle b
          left join skill s on s.id=b.skill_id
          left join battle_participant p on p.battle_id=b.id
          left join user_account u on u.id=p.user_id
          left join player_rating_event r on r.battle_id=b.id and r.user_id=p.user_id
         where (cast(? as varchar) is null or b.status=cast(? as varchar))
         group by b.id,s.name
         order by b.created_at desc,b.id desc
         limit ? offset ?
        """, normalized, normalized, safeLimit, safeOffset);
  }
}

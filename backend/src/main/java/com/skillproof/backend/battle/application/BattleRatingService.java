package com.skillproof.backend.battle.application;

import com.skillproof.backend.common.domain.BusinessException;
import com.skillproof.backend.identity.domain.AuthenticatedActor;
import com.skillproof.backend.identity.domain.UserRole;
import com.skillproof.backend.identity.application.LearningAccountPolicy;
import com.skillproof.backend.battle.infrastructure.BattleRatingJdbcRepository;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class BattleRatingService {
  private final BattleRatingJdbcRepository repository;
  public BattleRatingService(BattleRatingJdbcRepository repository) { this.repository=repository; }

  @Transactional(readOnly=true)
  public Map<String,Object> current(AuthenticatedActor actor) { requireLearner(actor);return repository.current(actor.userId()); }

  @Transactional(readOnly=true)
  public List<Map<String,Object>> history(AuthenticatedActor actor,int limit,int offset) {
    requireLearner(actor);return repository.history(actor.userId(),Math.min(100,Math.max(1,limit)),Math.max(0,offset));
  }

  private void requireLearner(AuthenticatedActor actor) {
    LearningAccountPolicy.requireLearningCapability(actor);
  }
}

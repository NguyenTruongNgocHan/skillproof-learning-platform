package com.skillproof.backend.battle.api;

import com.skillproof.backend.battle.application.BattleRatingService;
import com.skillproof.backend.identity.domain.AuthenticatedActor;
import java.util.List;
import java.util.Map;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Learner-only rating and rating-history endpoints. */
@RestController
@RequestMapping("/api/v1/me/battle-rating")
public class BattleRatingController {
  private final BattleRatingService ratings;
  public BattleRatingController(BattleRatingService ratings) { this.ratings=ratings; }

  @GetMapping
  public Map<String,Object> current(@AuthenticationPrincipal AuthenticatedActor actor) { return ratings.current(actor); }

  @GetMapping("/history")
  public List<Map<String,Object>> history(@AuthenticationPrincipal AuthenticatedActor actor,
      @RequestParam(defaultValue="30") int limit,@RequestParam(defaultValue="0") int offset) {
    return ratings.history(actor,limit,offset);
  }
}

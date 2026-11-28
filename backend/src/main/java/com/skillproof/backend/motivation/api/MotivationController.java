package com.skillproof.backend.motivation.api;
import com.skillproof.backend.motivation.application.MotivationService;import java.util.*;import org.springframework.web.bind.annotation.*;
@RestController @RequestMapping("/api/v1/leaderboards") public class MotivationController {private final MotivationService service;public MotivationController(MotivationService s){service=s;}@GetMapping("/{periodKey}") public List<Map<String,Object>> leaderboard(@PathVariable String periodKey,@RequestParam(defaultValue="50")int limit){return service.leaderboard(periodKey,limit);}}

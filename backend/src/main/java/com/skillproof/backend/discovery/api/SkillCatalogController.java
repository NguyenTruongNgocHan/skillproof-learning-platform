package com.skillproof.backend.discovery.api;

import com.skillproof.backend.discovery.application.SkillCatalogService;
import java.util.List;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/skills")
public class SkillCatalogController {
  private final SkillCatalogService service;

  public SkillCatalogController(SkillCatalogService service) {
    this.service = service;
  }

  @GetMapping
  public List<Map<String, Object>> activeSkills() {
    return service.activeSkills();
  }
}

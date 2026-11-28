package com.skillproof.backend.discovery.application;

import com.skillproof.backend.discovery.infrastructure.SkillCatalogJdbcRepository;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SkillCatalogService {
  private final SkillCatalogJdbcRepository repository;

  public SkillCatalogService(SkillCatalogJdbcRepository repository) {
    this.repository = repository;
  }

  @Transactional(readOnly = true)
  public List<Map<String, Object>> activeSkills() {
    return repository.activeSkills();
  }
}

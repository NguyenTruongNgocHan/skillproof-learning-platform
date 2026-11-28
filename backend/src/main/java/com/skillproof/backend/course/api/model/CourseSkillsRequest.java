package com.skillproof.backend.course.api.model;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public record CourseSkillsRequest(List<Item> skills) {
  public record Item(UUID skillId, BigDecimal weight) {}
}

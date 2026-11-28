package com.skillproof.backend.course.domain;

import java.math.BigDecimal;
import java.util.UUID;

/** A weighted skill label used to explain course recommendations. */
public record CourseSkillAssignment(UUID skillId, BigDecimal weight) {}

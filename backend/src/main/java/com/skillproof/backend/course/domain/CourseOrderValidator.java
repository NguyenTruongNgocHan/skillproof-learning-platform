package com.skillproof.backend.course.domain;

import com.skillproof.backend.common.domain.BusinessException;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;

/** Validates that a reorder request is a permutation of the current children. */
public final class CourseOrderValidator {
  private CourseOrderValidator() { }

  public static void requireExactPermutation(List<UUID> current, List<UUID> requested, String field) {
    if (current == null || requested == null || current.size() != requested.size()) invalid(field);
    var currentSet = new HashSet<>(current);
    var requestedSet = new HashSet<>(requested);
    if (currentSet.size() != current.size() || requestedSet.size() != requested.size()
        || requestedSet.contains(null) || !currentSet.equals(requestedSet)) invalid(field);
  }

  private static void invalid(String field) {
    throw BusinessException.badRequest("INVALID_ORDER", field + " must contain every current child id exactly once");
  }
}

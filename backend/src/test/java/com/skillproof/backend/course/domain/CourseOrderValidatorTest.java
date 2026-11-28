package com.skillproof.backend.course.domain;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.skillproof.backend.common.domain.BusinessException;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class CourseOrderValidatorTest {
  private final UUID first = UUID.randomUUID();
  private final UUID second = UUID.randomUUID();

  @Test
  void acceptsExactPermutationIncludingEmptyCollection() {
    assertDoesNotThrow(() -> CourseOrderValidator.requireExactPermutation(
        List.of(first, second), List.of(second, first), "moduleIds"));
    assertDoesNotThrow(() -> CourseOrderValidator.requireExactPermutation(List.of(), List.of(), "moduleIds"));
  }

  @Test
  void rejectsMissingExtraDuplicateAndNullIds() {
    for (List<UUID> requested : List.of(List.of(first), List.of(first, second, UUID.randomUUID()),
        List.of(first, first))) {
      BusinessException error = assertThrows(BusinessException.class,
          () -> CourseOrderValidator.requireExactPermutation(List.of(first, second), requested, "moduleIds"));
      assertEquals("INVALID_ORDER", error.code());
    }
    BusinessException nullId = assertThrows(BusinessException.class,
        () -> CourseOrderValidator.requireExactPermutation(List.of(first), java.util.Arrays.asList((UUID)null), "moduleIds"));
    assertEquals("INVALID_ORDER", nullId.code());
  }
}

package com.skillproof.backend.quiz.application;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class QuestionContributionServiceTest {
  @Test
  void exactMatchIgnoresCaseAndPunctuation() {
    String first = QuestionContributionService.normalize("Cơ sở dữ liệu?");
    String second = QuestionContributionService.normalize("CƠ SỞ DỮ LIỆU!");
    assertThat(QuestionContributionService.similarity(first, second)).isEqualTo(1);
  }

  @Test
  void sharedKeywordAloneProducesLowSimilarity() {
    assertThat(QuestionContributionService.similarity("mạng máy tính", "máy trạng thái"))
        .isEqualTo(0.2);
  }
}

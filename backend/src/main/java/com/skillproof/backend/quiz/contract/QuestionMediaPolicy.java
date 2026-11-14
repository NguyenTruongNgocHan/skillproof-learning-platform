package com.skillproof.backend.quiz.contract;

import java.util.UUID;

public interface QuestionMediaPolicy {
  void write(UUID actor, UUID revision);

  void read(UUID actor, UUID revision);

  default void readAsset(UUID actor, UUID revision, UUID media) {
    read(actor, revision);
  }
}

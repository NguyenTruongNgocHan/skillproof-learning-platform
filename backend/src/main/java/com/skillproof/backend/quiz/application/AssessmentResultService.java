package com.skillproof.backend.quiz.application;

import com.skillproof.backend.quiz.infrastructure.AssessmentResultJdbcRepository;
import java.util.UUID;
import org.springframework.stereotype.Service;

@Service
public class AssessmentResultService {
  private final AssessmentResultJdbcRepository repository;
  public AssessmentResultService(AssessmentResultJdbcRepository repository){this.repository=repository;}
  public void finalizeAttempt(UUID attemptId){repository.finalizeAttempt(attemptId);}
}

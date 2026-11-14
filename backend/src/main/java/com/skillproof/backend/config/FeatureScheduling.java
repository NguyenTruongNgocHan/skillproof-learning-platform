package com.skillproof.backend.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.*;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;

@org.springframework.context.annotation.Profile("!test")
@Configuration
@EnableScheduling
public class FeatureScheduling {
  @Bean
  public ThreadPoolTaskScheduler taskScheduler(
      @Value("${skillproof.scheduler.threads:8}") int threads) {
    if (threads < 4 || threads > 64)
      throw new IllegalArgumentException("Use 4..64 scheduler threads");
    var scheduler = new ThreadPoolTaskScheduler();
    scheduler.setPoolSize(threads);
    scheduler.setThreadNamePrefix("skillproof-background-");
    scheduler.setRemoveOnCancelPolicy(true);
    scheduler.setWaitForTasksToCompleteOnShutdown(true);
    scheduler.setAwaitTerminationSeconds(30);
    return scheduler;
  }
}

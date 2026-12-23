package com.capstone.rag.config;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;

class EvaluationPropertiesTest {

  @Configuration(proxyBeanMethods = false)
  @EnableConfigurationProperties(EvaluationProperties.class)
  static class Config {}

  private final ApplicationContextRunner runner =
      new ApplicationContextRunner().withUserConfiguration(Config.class);

  @Test
  void theModeIsFullUnlessSet() {
    runner.run(c ->
        assertThat(c.getBean(EvaluationProperties.class).mode())
            .isEqualTo(EvaluationProperties.Mode.FULL));
    runner
        .withPropertyValues("rag.evaluation.mode=ingest-only")
        .run(c ->
            assertThat(c.getBean(EvaluationProperties.class).mode())
                .isEqualTo(EvaluationProperties.Mode.INGEST_ONLY));
  }

  @Test
  void aMistypedModeStopsStartup() {
    runner
        .withPropertyValues("rag.evaluation.mode=ingest-olny")
        .run(c -> assertThat(c).hasFailed());
  }
}

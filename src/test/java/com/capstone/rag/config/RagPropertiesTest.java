package com.capstone.rag.config;

import static com.capstone.rag.support.FailureMessages.mentionsProperty;
import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;

class RagPropertiesTest {

  @Configuration(proxyBeanMethods = false)
  @EnableConfigurationProperties(RagProperties.class)
  static class Config {}

  private final ApplicationContextRunner runner =
      new ApplicationContextRunner()
          .withUserConfiguration(Config.class)
          .withPropertyValues(
              "rag.chunking.size=512",
              "rag.chunking.overlap=50",
              "rag.embedding.provider=voyage-ai",
              "rag.embedding.model=voyage-3.5",
              "rag.embedding.dimensions=1024");

  @Test
  void bindsTheDefaults() {
    runner.run(context -> {
      RagProperties properties = context.getBean(RagProperties.class);
      assertThat(properties.chunking()).isEqualTo(new RagProperties.Chunking(512, 50));
      assertThat(properties.embedding())
          .isEqualTo(
              new RagProperties.Embedding(
                  "voyage-ai",
                  "voyage-3.5",
                  1024,
                  new RagProperties.Batch(128, 100_000),
                  new RagProperties.Retry(3, Duration.ofSeconds(1))));
    });
  }

  @Test
  void blankModelFailsAndNamesTheProperty() {
    runner
        .withPropertyValues("rag.embedding.model=")
        .run(context -> {
          assertThat(context).hasFailed();
          assertThat(mentionsProperty(context.getStartupFailure(), "rag.embedding.model")).isTrue();
        });
  }

  @Test
  void negativeOverlapFails() {
    runner
        .withPropertyValues("rag.chunking.overlap=-1")
        .run(context -> assertThat(context).hasFailed());
  }

  @Test
  void overlapAsLargeAsTheChunkFails() {
    runner
        .withPropertyValues("rag.chunking.overlap=512")
        .run(context -> assertThat(context).hasFailed());
  }

  @Test
  void missingChunkingSectionFails() {
    new ApplicationContextRunner()
        .withUserConfiguration(Config.class)
        .withPropertyValues(
            "rag.embedding.provider=voyage-ai",
            "rag.embedding.model=voyage-3.5",
            "rag.embedding.dimensions=1024")
        .run(context -> assertThat(context).hasFailed());
  }
}

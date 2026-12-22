package com.capstone.rag.embedding;

import static com.capstone.rag.support.FailureMessages.mentionsProperty;
import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;

class VoyagePropertiesTest {

  @Configuration(proxyBeanMethods = false)
  @EnableConfigurationProperties(VoyageProperties.class)
  static class Config {}

  private final ApplicationContextRunner runner =
      new ApplicationContextRunner()
          .withUserConfiguration(Config.class)
          .withPropertyValues(
              "rag.embedding.voyage.base-url=https://api.voyageai.com/v1",
              "rag.embedding.voyage.api-key=test-voyage-key");

  @Test
  void bindsValuesAndTimeoutDefaults() {
    runner.run(context -> {
      VoyageProperties properties = context.getBean(VoyageProperties.class);
      assertThat(properties.baseUrl()).isEqualTo("https://api.voyageai.com/v1");
      assertThat(properties.apiKey()).isEqualTo("test-voyage-key");
      assertThat(properties.connectTimeout()).isEqualTo(Duration.ofSeconds(5));
      assertThat(properties.readTimeout()).isEqualTo(Duration.ofSeconds(30));
    });
  }

  @Test
  void blankApiKeyFailsWithoutPrintingAValue() {
    runner
        .withPropertyValues("rag.embedding.voyage.api-key=")
        .run(context -> {
          assertThat(context).hasFailed();
          assertThat(mentionsProperty(context.getStartupFailure(), "rag.embedding.voyage.api-key"))
              .isTrue();
        });
  }

  @Test
  void plainHttpBaseUrlFails() {
    runner
        .withPropertyValues("rag.embedding.voyage.base-url=http://api.voyageai.com/v1")
        .run(context -> assertThat(context).hasFailed());
  }

  @Test
  void toStringNeverShowsTheApiKey() {
    runner.run(context ->
        assertThat(context.getBean(VoyageProperties.class).toString())
            .doesNotContain("test-voyage-key"));
  }
}

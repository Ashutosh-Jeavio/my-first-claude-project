package com.example.students.config;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

class AppPropertiesTest {

  private final ApplicationContextRunner runner =
      new ApplicationContextRunner().withUserConfiguration(PropertiesConfig.class);

  @EnableConfigurationProperties(AppProperties.class)
  static class PropertiesConfig {}

  @Test
  void bindsAllowedOrigins() {
    runner
        .withPropertyValues("app.cors.allowed-origins=http://localhost:4200")
        .run(context ->
            assertThat(context.getBean(AppProperties.class).cors().allowedOrigins())
                .containsExactly("http://localhost:4200"));
  }

  @Test
  void emptyOriginsAreAllowed() {
    runner
        .withPropertyValues("app.cors.allowed-origins=")
        .run(context -> {
          assertThat(context).hasNotFailed();
          assertThat(context.getBean(AppProperties.class).cors().allowedOrigins()).isEmpty();
        });
  }

  @Test
  void absentOriginsAreAllowed() {
    runner.run(context -> {
      assertThat(context).hasNotFailed();
      assertThat(context.getBean(AppProperties.class).cors().allowedOrigins()).isEmpty();
    });
  }
}

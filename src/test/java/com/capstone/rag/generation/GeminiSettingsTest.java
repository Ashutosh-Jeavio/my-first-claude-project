package com.capstone.rag.generation;

import static org.assertj.core.api.Assertions.assertThat;

import com.google.genai.types.HttpOptions;
import java.io.IOException;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.ai.model.google.genai.autoconfigure.chat.GoogleGenAiChatProperties;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.ConfigurationPropertySources;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.io.ClassPathResource;
import org.springframework.mock.env.MockEnvironment;

class GeminiSettingsTest {

  @Test
  void theModelAndItsParametersComeFromApplicationYml() throws IOException {
    MockEnvironment environment = new MockEnvironment();
    new YamlPropertySourceLoader()
        .load("application", new ClassPathResource("application.yml"))
        .forEach(environment.getPropertySources()::addLast);
    GoogleGenAiChatProperties chat =
        new Binder(ConfigurationPropertySources.get(environment))
            .bind("spring.ai.google.genai.chat", GoogleGenAiChatProperties.class)
            .get();

    assertThat(chat.getOptions().getModel()).isEqualTo("gemini-2.5-flash");
    assertThat(chat.getOptions().getTemperature()).isEqualTo(0.1);
    assertThat(chat.getOptions().getMaxOutputTokens()).isEqualTo(1024);
    assertThat(chat.getOptions().getThinkingBudget()).isZero();
  }

  @Test
  void theClientHasATimeoutAndLeavesRetryingToSpringAi() {
    HttpOptions options = GeminiClientConfig.httpOptions(Duration.ofSeconds(30));
    assertThat(options.timeout()).contains(30_000);
    assertThat(options.retryOptions().orElseThrow().attempts()).contains(1);
  }
}

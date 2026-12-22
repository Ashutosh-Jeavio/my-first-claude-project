package com.capstone.rag;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.io.ClassPathResource;
import org.springframework.mock.env.MockEnvironment;

class ApplicationYmlSecretsTest {

  @ParameterizedTest
  @CsvSource({
    "spring.datasource.url, PGVECTOR_URL",
    "spring.datasource.username, PGVECTOR_USER",
    "spring.datasource.password, PGVECTOR_PASSWORD",
    "rag.embedding.voyage.api-key, VOYAGE_API_KEY",
    "spring.ai.google.genai.api-key, GEMINI_API_KEY",
    "rag.audit.hmac-key, RAG_AUDIT_HMAC_KEY"
  })
  void eachRequiredSecretIsAnUnresolvedPlaceholderWithoutItsEnvVar(String key, String variable)
      throws IOException {
    // A mock environment, so the machine's real variables never leak into the assertion.
    MockEnvironment environment = new MockEnvironment();
    new YamlPropertySourceLoader()
        .load("application", new ClassPathResource("application.yml"))
        .forEach(environment.getPropertySources()::addLast);

    assertThatThrownBy(() -> environment.getProperty(key))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining(variable);
  }
}

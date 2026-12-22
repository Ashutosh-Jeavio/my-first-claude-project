package com.capstone.rag.config;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.capstone.rag.Application;
import java.util.List;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.SpringApplication;
import org.springframework.mock.env.MockEnvironment;

class RequiredSecretsCheckTest {

  private static final List<String> VARIABLES =
      List.of(
          "PGVECTOR_URL",
          "PGVECTOR_USER",
          "PGVECTOR_PASSWORD",
          "VOYAGE_API_KEY",
          "GEMINI_API_KEY",
          "RAG_AUDIT_HMAC_KEY");

  @ParameterizedTest
  @ValueSource(
      strings = {
        "PGVECTOR_URL",
        "PGVECTOR_USER",
        "PGVECTOR_PASSWORD",
        "VOYAGE_API_KEY",
        "GEMINI_API_KEY",
        "RAG_AUDIT_HMAC_KEY"
      })
  void aMissingOrBlankVariableIsNamedWithoutAnyValue(String variable) {
    MockEnvironment missing = environmentWithout(variable);
    MockEnvironment blank = environmentWithout(variable).withProperty(variable, "  ");

    for (MockEnvironment environment : List.of(missing, blank)) {
      assertThatThrownBy(() -> RequiredSecretsCheck.verify(environment))
          .isInstanceOf(IllegalStateException.class)
          .hasMessageContaining(variable)
          .hasMessageNotContaining("fake-value");
    }
  }

  @ParameterizedTest
  @ValueSource(strings = "")
  void passesWhenEveryVariableIsSet(String none) {
    assertThatCode(() -> RequiredSecretsCheck.verify(environmentWithout(none)))
        .doesNotThrowAnyException();
  }

  /** The lazy tools profile must not put off the check until a secret is first used. */
  @ParameterizedTest
  @ValueSource(strings = {"default", "tools"})
  void theApplicationRefusesToStart(String profile) {
    assertThatThrownBy(() ->
            new SpringApplication(Application.class)
                .run(
                    "--spring.profiles.active=" + profile,
                    "--tool=get_embedding_model_info",
                    "--PGVECTOR_URL=jdbc:postgresql://localhost:1/none",
                    "--PGVECTOR_USER=test",
                    "--PGVECTOR_PASSWORD=test",
                    "--VOYAGE_API_KEY=",
                    "--GEMINI_API_KEY=test-gemini-key",
                    "--RAG_AUDIT_HMAC_KEY=test-audit-key-0123456789-0123456789"))
        .hasStackTraceContaining("VOYAGE_API_KEY");
  }

  private static MockEnvironment environmentWithout(String excluded) {
    MockEnvironment environment = new MockEnvironment();
    VARIABLES.stream()
        .filter(name -> !name.equals(excluded))
        .forEach(name -> environment.setProperty(name, "fake-value"));
    return environment;
  }
}

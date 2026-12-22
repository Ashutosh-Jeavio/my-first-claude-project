package com.capstone.rag.tools;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class ErrorTextTest {

  @Test
  void removesCredentialsFromAUrlAndKeepsTheHost() {
    // Concatenated so the source holds no credentialed URL.
    String message = "refused: " + "jdbc:postgresql://" + "someone:hunter2" + "@db.local/rag";

    assertThat(ErrorText.redact(message)).doesNotContain("hunter2").contains("db.local/rag");
  }

  @ParameterizedTest
  @ValueSource(strings = {"password", "PWD", "api-key", "apikey", "token"})
  void masksSecretValues(String name) {
    assertThat(ErrorText.redact(name + "=abc123&ssl=true")).isEqualTo(name + "=***&ssl=true");
  }

  @Test
  void masksTheDatabaseUserName() {
    assertThat(ErrorText.redact("password authentication failed for user \"someone\""))
        .doesNotContain("someone");
  }

  @Test
  void nullMessageBecomesUnknownError() {
    assertThat(ErrorText.redact(null)).isEqualTo("unknown error");
  }
}

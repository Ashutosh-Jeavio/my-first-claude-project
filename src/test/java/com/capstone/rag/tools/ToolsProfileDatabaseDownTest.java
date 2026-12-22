package com.capstone.rag.tools;

import static org.assertj.core.api.Assertions.assertThat;

import com.capstone.rag.Application;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.ConfigurableApplicationContext;

/** Starts the real tools profile with its pooled datasource and no database behind it. */
@ExtendWith(OutputCaptureExtension.class)
class ToolsProfileDatabaseDownTest {

  @Test
  void theAppStartsAndCheckPgvectorReportsDown(CapturedOutput output) {
    ConfigurableApplicationContext context =
        new SpringApplication(Application.class)
            .run(
                "--spring.profiles.active=tools",
                "--tool=check_pgvector",
                "--PGVECTOR_URL=jdbc:postgresql://localhost:1/none",
                "--PGVECTOR_USER=test",
                "--PGVECTOR_PASSWORD=test",
                "--VOYAGE_API_KEY=test-voyage-key",
                "--GEMINI_API_KEY=test-gemini-key",
                "--RAG_AUDIT_HMAC_KEY=test-audit-key-0123456789-0123456789");

    assertThat(SpringApplication.exit(context)).isEqualTo(1);
    assertThat(output.getOut()).contains("{\"status\":\"DOWN\"");
  }
}

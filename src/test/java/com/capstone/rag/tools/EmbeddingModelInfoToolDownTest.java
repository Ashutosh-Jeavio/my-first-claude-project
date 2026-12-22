package com.capstone.rag.tools;

import static org.assertj.core.api.Assertions.assertThat;

import com.capstone.rag.config.RagProperties;
import com.capstone.rag.embedding.VoyageProperties;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

class EmbeddingModelInfoToolDownTest {

  @Test
  void stillReportsTheConfigurationWhenTheDatabaseIsUnreachable() {
    EmbeddingModelInfoTool tool =
        new EmbeddingModelInfoTool(
            new JdbcTemplate(new DriverManagerDataSource("jdbc:postgresql://localhost:1/none")),
            new RagProperties(
                new RagProperties.Chunking(512, 50),
                new RagProperties.Embedding(
                    "voyage-ai",
                    "voyage-3.5",
                    1024,
                    new RagProperties.Batch(128, 100_000),
                    new RagProperties.Retry(3, Duration.ofSeconds(1)))),
            new VoyageProperties(
                "https://voyage.test/v1",
                "test-voyage-key",
                Duration.ofSeconds(5),
                Duration.ofSeconds(30)));

    ToolResult result = tool.run(new DefaultApplicationArguments());

    assertThat(result.exitCode()).isEqualTo(1);
    assertThat(result.body())
        .containsEntry("provider", "voyage-ai")
        .containsEntry("model", "voyage-3.5")
        .containsEntry("dimensions", 1024)
        .containsEntry("tableDimensions", null)
        .containsKey("error");
  }
}

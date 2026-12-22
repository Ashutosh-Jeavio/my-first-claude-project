package com.capstone.rag.tools;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.capstone.rag.config.RagProperties;
import com.capstone.rag.embedding.VoyageProperties;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.jdbc.core.JdbcTemplate;

class EmbeddingModelInfoToolMissingTableTest {

  @Test
  void aDatabaseWithoutTheTableIsNotAFailure() {
    JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);
    when(jdbcTemplate.queryForList(anyString(), eq(Integer.class))).thenReturn(List.of());
    EmbeddingModelInfoTool tool =
        new EmbeddingModelInfoTool(
            jdbcTemplate,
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

    assertThat(result.exitCode()).isZero();
    assertThat(result.body()).containsEntry("tableDimensions", null).doesNotContainKey("error");
  }
}

package com.capstone.rag.tools;

import static org.assertj.core.api.Assertions.assertThat;

import com.capstone.rag.support.IntegrationTest;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.jdbc.core.JdbcTemplate;

@IntegrationTest
class CheckPgvectorToolIT {

  @Autowired private CheckPgvectorTool tool;
  @Autowired private JdbcTemplate jdbcTemplate;

  @AfterEach
  void emptyTheTable() {
    jdbcTemplate.update("delete from document_chunks");
  }

  @Test
  void reportsUpWithVersionsAndTableStats() {
    ToolResult result = tool.run(new DefaultApplicationArguments());

    assertThat(result.exitCode()).isZero();
    assertThat(result.body()).containsEntry("status", "UP");
    assertThat((String) result.body().get("postgresVersion")).startsWith("PostgreSQL");
    assertThat((String) result.body().get("pgvectorVersion")).isNotBlank();
    Map<?, ?> chunks = chunksTable(result);
    assertThat(chunks.get("rowCount")).isEqualTo(0L);
    assertThat((String) chunks.get("totalSize")).isNotBlank();
    assertThat((List<?>) chunks.get("indexes")).anyMatch("idx_document_chunks_embedding"::equals);
  }

  @Test
  void countsTheRows() {
    jdbcTemplate.update(
        "insert into document_chunks (id, content, embedding)"
            + " values (gen_random_uuid(), 'x', array_fill(1, array[1024])::vector)");

    assertThat(chunksTable(tool.run(new DefaultApplicationArguments())).get("rowCount"))
        .isEqualTo(1L);
  }

  @Test
  void countsATableWhoseNameNeedsQuoting() {
    jdbcTemplate.execute("create table \"Odd \"\"Name\" (id int)");
    try {
      ToolResult result = tool.run(new DefaultApplicationArguments());

      assertThat(result.body()).containsEntry("status", "UP");
      assertThat((List<?>) result.body().get("tables"))
          .anyMatch(table -> "Odd \"Name".equals(((Map<?, ?>) table).get("name")));
    } finally {
      jdbcTemplate.execute("drop table \"Odd \"\"Name\"");
    }
  }

  private static Map<?, ?> chunksTable(ToolResult result) {
    return ((List<?>) result.body().get("tables"))
        .stream()
            .map(table -> (Map<?, ?>) table)
            .filter(table -> "document_chunks".equals(table.get("name")))
            .findFirst()
            .orElseThrow();
  }
}

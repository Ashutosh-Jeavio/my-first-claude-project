package com.capstone.rag.evaluation;

import static org.assertj.core.api.Assertions.assertThat;

import com.capstone.rag.support.FakeEmbeddingConfig;
import com.capstone.rag.support.IntegrationTest;
import com.capstone.rag.support.StubChatModel;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

@IntegrationTest
@ActiveProfiles("eval")
@Import({FakeEmbeddingConfig.class, StubChatModel.Config.class})
class EvaluationRunnerIT {

  private static final Path WORK = createWork();

  @Autowired private JdbcTemplate jdbc;

  @DynamicPropertySource
  static void settings(DynamicPropertyRegistry registry) {
    String prefix = "rag.ingestion.connectors[0].";
    registry.add(prefix + "id", () -> "eval");
    registry.add(prefix + "root", () -> WORK.resolve("corpus").toString());
    registry.add(prefix + "tenant-id", () -> "eval");
    registry.add(prefix + "sensitivity-label", () -> "internal");
    registry.add(prefix + "allowed-roles", () -> "eval");
    registry.add("rag.retrieval.similarity-threshold", () -> "0.0");
    registry.add("rag.retrieval.rate-limit.per-caller", () -> "100000");
    registry.add("rag.retrieval.rate-limit.per-tenant", () -> "100000");
  }

  // The runner runs as the application starts.
  @Test
  void writesThreeRunsANoRetrievalRunAndASummaryPerK() throws IOException {
    JsonNode report = new ObjectMapper().readTree(results().toFile());

    assertThat(report.path("runs"))
        .extracting(run -> run.path("k").asInt())
        .containsExactly(3, 5, 7);
    report
        .path("runs")
        .forEach(run -> {
          assertThat(run.path("results")).hasSize(20);
          JsonNode first = run.path("results").get(0);
          assertThat(first.has("isFallback")).isTrue();
          assertThat(first.path("retrievedCount").asInt()).isPositive();
          assertThat(first.path("error").isNull()).isTrue();
        });
    assertThat(report.path("noRetrieval")).hasSize(4);
    assertThat(report.path("summaries")).hasSize(3);
    assertThat(report.path("summaries").get(0).path("errors").asInt()).isZero();

    jdbc.update("delete from document_chunks");
    jdbc.update("delete from source_documents");
    jdbc.update("delete from ingestion_audit_records");
  }

  private static Path results() throws IOException {
    try (Stream<Path> files = Files.list(WORK)) {
      List<Path> results =
          files.filter(file -> file.getFileName().toString().startsWith("results-")).toList();
      assertThat(results).hasSize(1);
      return results.get(0);
    }
  }

  private static Path createWork() {
    try {
      Path work = Files.createTempDirectory("eval-it");
      Files.createDirectory(work.resolve("corpus"));
      return work;
    } catch (IOException failure) {
      throw new UncheckedIOException(failure);
    }
  }
}

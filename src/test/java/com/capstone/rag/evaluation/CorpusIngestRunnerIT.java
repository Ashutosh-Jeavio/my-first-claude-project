package com.capstone.rag.evaluation;

import static org.assertj.core.api.Assertions.assertThat;

import com.capstone.rag.support.FakeEmbeddingConfig;
import com.capstone.rag.support.IntegrationTest;
import com.capstone.rag.support.StubChatModel;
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
class CorpusIngestRunnerIT {

  private static final Path WORK = createWork();

  @DynamicPropertySource
  static void settings(DynamicPropertyRegistry registry) {
    String prefix = "rag.ingestion.connectors[0].";
    registry.add(prefix + "id", () -> "eval");
    registry.add(prefix + "root", () -> WORK.resolve("corpus").toString());
    registry.add(prefix + "tenant-id", () -> "eval");
    registry.add(prefix + "sensitivity-label", () -> "internal");
    registry.add(prefix + "allowed-roles", () -> "eval");
    registry.add("rag.evaluation.mode", () -> "ingest-only");
  }

  @Autowired private JdbcTemplate jdbc;
  @Autowired private StubChatModel chat;
  @Autowired private CorpusLoader loader;

  @Test
  void storesBothCorporaAsksNothingAndWritesNoResults() throws IOException {
    assertThat(count("source_documents")).isEqualTo(14);
    assertThat(count("retrieval_audit_records")).isZero();
    assertThat(chat.prompts()).isEmpty();
    try (Stream<Path> files = Files.list(WORK)) {
      assertThat(files.map(f -> f.getFileName().toString()))
          .noneMatch(n -> n.startsWith("results-"));
    }
  }

  @Test
  void loadingAgainReplacesRatherThanAdds() throws IOException {
    int chunks = count("document_chunks");
    loader.load(List.of(Path.of("eval/corpus"), Path.of("eval/corpus-long")));
    assertThat(count("document_chunks")).isEqualTo(chunks);
    assertThat(count("source_documents")).isEqualTo(14);
  }

  private int count(String table) {
    return jdbc.queryForObject("select count(*) from " + table, Integer.class);
  }

  private static Path createWork() {
    try {
      Path work = Files.createTempDirectory("ingest-only-it");
      Files.createDirectory(work.resolve("corpus"));
      return work;
    } catch (IOException failure) {
      throw new UncheckedIOException(failure);
    }
  }
}

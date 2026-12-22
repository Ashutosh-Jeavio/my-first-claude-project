package com.capstone.rag.ingestion;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;

import com.capstone.rag.chunking.Chunker;
import com.capstone.rag.documentloader.DocumentLoader;
import com.capstone.rag.documentloader.DocumentSource;
import com.capstone.rag.support.Documents;
import com.capstone.rag.support.FakeEmbeddingConfig;
import com.capstone.rag.support.IntegrationTest;
import com.capstone.rag.tools.CheckPgvectorTool;
import com.capstone.rag.vectorstore.VectorStoreService;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.stream.IntStream;
import javax.sql.DataSource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

@IntegrationTest
@Import(FakeEmbeddingConfig.class)
class IngestionPipelineIT {

  private static final Path ROOT = createRoot();

  @Autowired private IngestionService service;
  @Autowired private DocumentLoader loader;
  @Autowired private Chunker chunker;
  @Autowired private CheckPgvectorTool checkPgvectorTool;
  @Autowired private JdbcTemplate jdbc;
  @Autowired private DataSource dataSource;
  @MockitoSpyBean private VectorStoreService store;

  @DynamicPropertySource
  static void connector(DynamicPropertyRegistry registry) {
    String prefix = "rag.ingestion.connectors[0].";
    registry.add(prefix + "id", () -> "handbook");
    registry.add(prefix + "root", ROOT::toString);
    registry.add(prefix + "tenant-id", () -> "test-tenant");
    registry.add(prefix + "sensitivity-label", () -> "internal");
    registry.add(prefix + "allowed-roles", () -> "employee");
  }

  @AfterEach
  void clean() {
    jdbc.update("delete from document_chunks");
    jdbc.update("delete from ingestion_audit_records");
    jdbc.update("delete from quarantined_items");
    jdbc.update("delete from source_documents");
  }

  @Test
  void aTenPagePdfIsStoredAndCounted() {
    DocumentSource source = write("ten.pdf", Documents.pdf(pages(10)));
    int expected = chunker.chunk(loader.load(source)).accepted().size();
    DocumentOutcome outcome = ingest(source);
    assertThat(expected).isGreaterThan(1);
    assertThat(outcome.storedChunks()).isEqualTo(expected);
    assertThat(storedRowCount()).isEqualTo((long) expected);
  }

  @Test
  void aCorruptFileDoesNotStopTheBatch() {
    List<DocumentOutcome> outcomes =
        service
            .ingest(
                List.of(
                    write("a.pdf", Documents.pdf("Alpha text")),
                    write("bad.pdf", "%PDF-1.7\nbroken".getBytes(UTF_8)),
                    write("c.docx", Documents.docx(d -> {}, "Gamma text"))))
            .outcomes();
    assertThat(outcomes)
        .extracting(DocumentOutcome::decision)
        .containsExactly(Decision.ACCEPTED, Decision.REJECTED, Decision.ACCEPTED);
    assertThat(count("ingestion_audit_records")).isEqualTo(3);
  }

  @Test
  void reIngestionReplacesWithoutDuplicates() {
    ingest(write("a.html", Documents.html("", "<p>Old wording</p>")));
    ingest(write("a.html", Documents.html("", "<p>New wording</p>")));
    assertThat(contents()).hasSize(1).allMatch(c -> c.contains("New wording"));
  }

  @Test
  void aFailureAfterTheDeleteKeepsTheOldChunks() {
    DocumentSource source = write("a.html", Documents.html("", "<p>Old wording</p>"));
    ingest(source);
    doThrow(new org.springframework.dao.DataAccessResourceFailureException("test"))
        .when(store)
        .save(any());
    write("a.html", Documents.html("", "<p>New wording</p>"));
    assertThat(ingest(source).reasonCode()).isEqualTo("STORE_FAILED");
    assertThat(contents()).hasSize(1).allMatch(c -> c.contains("Old wording"));
  }

  @Test
  void aQuarantinedReIngestRemovesTheOldChunks() {
    ingest(write("a.html", Documents.html("", "<p>Old wording</p>")));
    DocumentOutcome outcome = ingest(write("a.html", Documents.html("", "<p>New</p><!-- x -->")));
    assertThat(outcome.decision()).isEqualTo(Decision.QUARANTINED);
    assertThat(contents()).isEmpty();
    assertThat(count("quarantined_items")).isEqualTo(1);
  }

  @Test
  void reIngestionLeavesOneSourceRowWithTheNewHash() {
    ingest(write("s.pdf", Documents.pdf("Old first page", "Old second page")));
    String oldHash = hash();
    ingest(write("s.pdf", Documents.pdf("New first page", "New second page")));
    assertThat(count("source_documents")).isEqualTo(1);
    assertThat(hash()).isNotEqualTo(oldHash);
    assertThat(
            jdbc.queryForObject(
                "select display_name || ' ' || array_length(page_starts, 1) from source_documents",
                String.class))
        .isEqualTo("s.pdf 2");
  }

  @Test
  void aFormatWithoutPagesStoresNoPageStarts() {
    ingest(write("n.html", Documents.html("", "<p>Wording</p>")));
    assertThat(
            jdbc.queryForObject(
                "select count(*) from source_documents where page_starts is null", Integer.class))
        .isEqualTo(1);
  }

  @Test
  void aQuarantinedReIngestRemovesTheSourceRow() {
    ingest(write("q.html", Documents.html("", "<p>Old wording</p>")));
    ingest(write("q.html", Documents.html("", "<p>New</p><!-- x -->")));
    assertThat(count("source_documents")).isZero();
  }

  @Test
  void aStoreFailureKeepsTheOldSourceRow() {
    DocumentSource source = write("f.html", Documents.html("", "<p>Old wording</p>"));
    ingest(source);
    String oldHash = hash();
    doThrow(new org.springframework.dao.DataAccessResourceFailureException("test"))
        .when(store)
        .save(any());
    write("f.html", Documents.html("", "<p>New wording</p>"));
    ingest(source);
    assertThat(hash()).isEqualTo(oldHash);
  }

  private String hash() {
    return jdbc.queryForObject("select document_hash from source_documents", String.class);
  }

  @Test
  void anOversizedBatchWritesNothing() {
    List<DocumentSource> sources = Collections.nCopies(51, write("a.pdf", Documents.pdf("x")));
    assertThatThrownBy(() -> service.ingest(sources)).isInstanceOf(BatchTooLargeException.class);
    assertThat(count("ingestion_audit_records")).isZero();
  }

  // Two writers of one document must not interleave, or chunks of both versions survive.
  @Test
  void aSecondWriterOfADocumentWaitsForTheFirst() throws Exception {
    DocumentSource source = write("a.html", Documents.html("", "<p>Wording</p>"));
    String documentId = ingest(source).documentId();
    try (Connection other = dataSource.getConnection();
        ExecutorService executor = Executors.newSingleThreadExecutor()) {
      other.setAutoCommit(false);
      try (PreparedStatement lock =
          other.prepareStatement("select pg_advisory_xact_lock(hashtextextended(?, 0))")) {
        lock.setString(1, documentId);
        lock.execute();
      }
      Future<DocumentOutcome> waiting = executor.submit(() -> ingest(source));
      assertThatThrownBy(() -> waiting.get(2, TimeUnit.SECONDS))
          .isInstanceOf(TimeoutException.class);
      other.commit();
      assertThat(waiting.get(30, TimeUnit.SECONDS).decision()).isEqualTo(Decision.ACCEPTED);
    }
  }

  private DocumentOutcome ingest(DocumentSource source) {
    return service.ingest(List.of(source)).outcomes().get(0);
  }

  private Long storedRowCount() {
    Object tables = checkPgvectorTool.run(new DefaultApplicationArguments()).body().get("tables");
    return ((List<?>) tables)
        .stream()
            .map(table -> (Map<?, ?>) table)
            .filter(table -> "document_chunks".equals(table.get("name")))
            .map(table -> (Long) table.get("rowCount"))
            .findFirst()
            .orElseThrow();
  }

  private List<String> contents() {
    return jdbc.queryForList("select content from document_chunks", String.class);
  }

  private int count(String table) {
    return jdbc.queryForObject("select count(*) from " + table, Integer.class);
  }

  private static String[] pages(int count) {
    return IntStream.rangeClosed(1, count)
        .mapToObj(page ->
            String.join(
                "\n",
                IntStream.rangeClosed(1, 40)
                    .mapToObj(
                        line -> "Section " + page + " line " + line + " of the test handbook.")
                    .toList()))
        .toArray(String[]::new);
  }

  private static DocumentSource write(String name, byte[] content) {
    try {
      return new DocumentSource("handbook", Files.write(ROOT.resolve(name), content).toUri(), null);
    } catch (IOException failure) {
      throw new UncheckedIOException(failure);
    }
  }

  private static Path createRoot() {
    try {
      return Files.createTempDirectory("ingestion-it");
    } catch (IOException failure) {
      throw new UncheckedIOException(failure);
    }
  }
}

package com.capstone.rag.ingestion;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.params.provider.Arguments.arguments;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.capstone.rag.chunking.Chunker;
import com.capstone.rag.chunking.ChunkingResult;
import com.capstone.rag.documentloader.DocumentLoader;
import com.capstone.rag.documentloader.DocumentSource;
import com.capstone.rag.documentloader.ExtractionFailedException;
import com.capstone.rag.documentloader.LoadReport;
import com.capstone.rag.documentloader.LoadedDocument;
import com.capstone.rag.documentloader.SourceLocation;
import com.capstone.rag.documentloader.SourceLocator;
import com.capstone.rag.documentloader.SourceRejectedException;
import com.capstone.rag.embedding.ChunkEmbedder;
import com.capstone.rag.embedding.VoyageEmbeddingException;
import com.capstone.rag.screening.DocumentQuarantinedException;
import com.capstone.rag.support.TestConnectors;
import com.capstone.rag.vectorstore.MissingMetadataException;
import java.net.URI;
import java.nio.file.Path;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.transaction.CannotCreateTransactionException;

class IngestionServiceTest {

  private final SourceLocator locator = mock(SourceLocator.class);
  private final DocumentLoader loader = mock(DocumentLoader.class);
  private final Chunker chunker = mock(Chunker.class);
  private final ChunkEmbedder embedder = mock(ChunkEmbedder.class);
  private final DocumentWriter writer = mock(DocumentWriter.class);
  private final IngestionAuditLog auditLog = mock(IngestionAuditLog.class);
  private final DefaultIngestionService service =
      new DefaultIngestionService(
          locator,
          new IngestionPipeline(loader, chunker, embedder),
          writer,
          new OutcomeRecorder(auditLog),
          TestConnectors.properties(Path.of(".")));

  @BeforeEach
  void stub() {
    when(locator.locate(any())).thenReturn(new SourceLocation("d".repeat(64), null, null, "a.pdf"));
    when(chunker.chunk(any())).thenReturn(new ChunkingResult(List.of(), List.of()));
    when(embedder.embed(any())).thenReturn(List.of());
  }

  static Stream<Arguments> failures() {
    return Stream.of(
        arguments(
            new SourceRejectedException(SourceRejectedException.Reason.FILE_TOO_LARGE, null),
            Decision.REJECTED,
            "FILE_TOO_LARGE"),
        arguments(
            new ExtractionFailedException(ExtractionFailedException.Reason.EMPTY_TEXT, "h"),
            Decision.REJECTED,
            "EMPTY_TEXT"),
        arguments(new VoyageEmbeddingException("x"), Decision.FAILED, "EMBEDDING_FAILED"),
        arguments(new MissingMetadataException("x"), Decision.FAILED, "MISSING_ACCESS_METADATA"),
        arguments(new DataAccessResourceFailureException("x"), Decision.FAILED, "STORE_FAILED"),
        arguments(new CannotCreateTransactionException("x"), Decision.FAILED, "STORE_FAILED"),
        arguments(new IllegalStateException("x"), Decision.FAILED, "INTERNAL_ERROR"));
  }

  @ParameterizedTest
  @MethodSource("failures")
  void oneFailureIsAuditedAndTheBatchContinues(
      RuntimeException failure, Decision decision, String code) {
    when(loader.load(any())).thenThrow(failure).thenReturn(document());
    List<DocumentOutcome> outcomes = service.ingest(List.of(source("a"), source("b"))).outcomes();
    assertThat(outcomes)
        .extracting(DocumentOutcome::decision)
        .containsExactly(decision, Decision.ACCEPTED);
    assertThat(outcomes.get(0).reasonCode()).isEqualTo(code);
    verify(auditLog, times(2)).record(any());
    verify(writer, never()).quarantineDocument(any(), any());
  }

  @Test
  void aQuarantinedDocumentIsWrittenToQuarantine() {
    when(loader.load(any())).thenThrow(quarantine());
    DocumentOutcome outcome = service.ingest(List.of(source("a"))).outcomes().get(0);
    assertThat(outcome.decision()).isEqualTo(Decision.QUARANTINED);
    assertThat(outcome.reasonCode()).isEqualTo("HIDDEN_TEXT");
    verify(writer, times(1)).quarantineDocument(any(), any());
    ArgumentCaptor<AuditEntry> entry = ArgumentCaptor.forClass(AuditEntry.class);
    verify(auditLog).record(entry.capture());
    assertThat(entry.getValue().documentHash()).isEqualTo("h");
    assertThat(entry.getValue().scanResults())
        .containsEntry("libraryVersion", "1")
        .containsEntry("rules", Map.of("RAG-08", 1));
  }

  @Test
  void aFailedQuarantineWriteIsAStoreFailure() {
    when(loader.load(any())).thenThrow(quarantine());
    doThrow(new DataAccessResourceFailureException("x"))
        .when(writer)
        .quarantineDocument(any(), any());
    DocumentOutcome outcome = service.ingest(List.of(source("a"))).outcomes().get(0);
    assertThat(outcome.decision()).isEqualTo(Decision.FAILED);
    assertThat(outcome.reasonCode()).isEqualTo("STORE_FAILED");
    verify(auditLog).record(any());
  }

  @Test
  void aLocatorFailureStillGivesAnAuditedOutcome() {
    when(locator.locate(any())).thenThrow(new IllegalStateException("x"));
    DocumentOutcome outcome = service.ingest(List.of(source("a"))).outcomes().get(0);
    assertThat(outcome.reasonCode()).isEqualTo("INTERNAL_ERROR");
    assertThat(outcome.documentId()).matches("[0-9a-f]{64}");
    verify(auditLog).record(any());
  }

  @Test
  void anOversizedBatchIsRefusedWhole() {
    List<DocumentSource> sources = Collections.nCopies(51, source("a"));
    assertThatThrownBy(() -> service.ingest(sources)).isInstanceOf(BatchTooLargeException.class);
    verifyNoInteractions(loader, auditLog);
  }

  @Test
  void anEmptyBatchDoesNothing() {
    assertThat(service.ingest(List.of()).outcomes()).isEmpty();
    verifyNoInteractions(loader, auditLog);
  }

  @Test
  void aFailingAuditWriteDoesNotStopTheBatch() {
    when(loader.load(any())).thenReturn(document());
    doThrow(new DataAccessResourceFailureException("x")).when(auditLog).record(any());
    assertThat(service.ingest(List.of(source("a"), source("b"))).outcomes())
        .extracting(DocumentOutcome::decision)
        .containsExactly(Decision.ACCEPTED, Decision.ACCEPTED);
  }

  private static DocumentQuarantinedException quarantine() {
    return new DocumentQuarantinedException(
        DocumentQuarantinedException.Reason.HIDDEN_TEXT, Map.of("RAG-08", 1), "h");
  }

  private static DocumentSource source(String name) {
    return new DocumentSource("handbook", URI.create("file:///" + name + ".pdf"), null);
  }

  private static LoadedDocument document() {
    return new LoadedDocument(
        "d".repeat(64),
        "text",
        Map.of(),
        new LoadReport("h", "application/pdf", Map.of(), List.of()),
        "a.pdf",
        List.of(0));
  }
}

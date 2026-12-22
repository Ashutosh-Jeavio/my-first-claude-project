package com.capstone.rag.retrieval;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.junit.jupiter.params.provider.Arguments.arguments;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.capstone.rag.chunking.Chunk;
import com.capstone.rag.config.CallerIdentity;
import com.capstone.rag.config.RetrievalProperties;
import com.capstone.rag.config.SensitivityLabel;
import com.capstone.rag.queryembedding.QueryEmbedder;
import com.capstone.rag.queryembedding.ScreenedQuestion;
import com.capstone.rag.vectorstore.ChunkStore;
import com.capstone.rag.vectorstore.RetrievalQuery;
import com.capstone.rag.vectorstore.StoredChunk;
import java.time.Clock;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.ArgumentCaptor;

class RetrievalServiceTest {

  private static final ScreenedQuestion QUESTION = new ScreenedQuestion("question", Map.of());
  private static final RetrievalSettings SETTINGS = new RetrievalSettings(5, 0.75);
  private static final CallerIdentity CALLER =
      new CallerIdentity("caller", "tenant", SensitivityLabel.INTERNAL, Set.of("employee"));

  private final QueryEmbedder embedder = mock(QueryEmbedder.class);
  private final ChunkStore store = mock(ChunkStore.class);
  private final SourceChecks checks = mock(SourceChecks.class);
  private final RetrievalService retriever =
      new RetrievalService(
          embedder,
          store,
          checks,
          new RateLimiter(
              new RetrievalProperties(5, 0.75, new RetrievalProperties.RateLimit(1, 10)),
              Clock.systemUTC()));

  static Stream<Arguments> incomplete() {
    Set<String> roles = Set.of("employee");
    return Stream.of(
        arguments(null, 5),
        arguments(new CallerIdentity("c", " ", SensitivityLabel.PUBLIC, roles), 5),
        arguments(new CallerIdentity("c", "t", null, roles), 5),
        arguments(new CallerIdentity("c", "t", SensitivityLabel.PUBLIC, Set.of()), 5),
        arguments(CALLER, 0));
  }

  @ParameterizedTest
  @MethodSource("incomplete")
  void anIncompleteRequestSearchesNothing(CallerIdentity caller, int topK) {
    RetrievalRequest request =
        new RetrievalRequest(QUESTION, caller, new RetrievalSettings(topK, 0.75));
    assertThatThrownBy(() -> retriever.retrieve(request))
        .isInstanceOf(IllegalArgumentException.class);
    verifyNoInteractions(embedder, store, checks);
  }

  @Test
  void theStoreGetsTheSettingsAndTheCallersFilters() {
    found();
    retriever.retrieve(new RetrievalRequest(QUESTION, CALLER, new RetrievalSettings(3, 0.5)));
    ArgumentCaptor<RetrievalQuery> query = ArgumentCaptor.forClass(RetrievalQuery.class);
    verify(store).search(query.capture());
    assertThat(query.getValue().topK()).isEqualTo(3);
    assertThat(query.getValue().similarityThreshold()).isEqualTo(0.5);
    assertThat(query.getValue().tenantId()).isEqualTo("tenant");
    assertThat(query.getValue().allowedLabels())
        .containsExactlyInAnyOrder(SensitivityLabel.PUBLIC, SensitivityLabel.INTERNAL);
    assertThat(query.getValue().roles()).containsExactly("employee");
  }

  @Test
  void chunksFailingAReCheckAreDroppedWithAReason() {
    found(
        stored("no-row", "internal", 0, 0.9),
        stored("held", "internal", 0, 0.89),
        stored("above", "restricted", 0, 0.88),
        stored("unlabelled", null, 0, 0.87),
        stored("good", "public", 0, 0.86));
    rows(
        Map.of(
            "held", row(true),
            "above", row(false),
            "unlabelled", row(false),
            "good", row(false)));
    RetrievalResult result = retrieve();
    assertThat(result.chunks()).extracting(c -> c.source().documentId()).containsExactly("good");
    assertThat(result.dropped())
        .extracting(DroppedRef::chunkId, DroppedRef::reason)
        .containsExactly(
            tuple("no-row-chunk", "no_source_record"),
            tuple("held-chunk", "quarantined"),
            tuple("above-chunk", "above_clearance"),
            tuple("unlabelled-chunk", "above_clearance"));
    assertThat(result.retrieved()).hasSize(5);
  }

  @Test
  void survivorsKeepScoreOrderWithNameAndPage() {
    found(stored("first", "internal", 150, 0.9), stored("second", "internal", 0, 0.8));
    rows(Map.of("first", row(false), "second", row(false)));
    RetrievalResult result = retrieve();
    assertThat(result.chunks())
        .extracting(RetrievedChunk::score, c -> c.source().documentName(), c -> c.source().page())
        .containsExactly(tuple(0.9, "name.pdf", 2), tuple(0.8, "name.pdf", 1));
  }

  @Test
  void aRateLimitedCallIsNotEmbedded() {
    found();
    retrieve();
    org.mockito.Mockito.clearInvocations(embedder, store);
    assertThatThrownBy(this::retrieve).isInstanceOf(RateLimitExceededException.class);
    verifyNoInteractions(embedder, store);
  }

  @Test
  void noSearchResultsMeansNoDatabaseReCheck() {
    found();
    assertThat(retrieve().chunks()).isEmpty();
    verifyNoInteractions(checks);
  }

  private RetrievalResult retrieve() {
    return retriever.retrieve(new RetrievalRequest(QUESTION, CALLER, SETTINGS));
  }

  private void found(StoredChunk... chunks) {
    when(embedder.embed(any())).thenReturn(new float[1]);
    when(store.search(any())).thenReturn(new ArrayList<>(List.of(chunks)));
  }

  private void rows(Map<String, SourceChecks.Row> rows) {
    when(checks.load(anyCollection())).thenReturn(new LinkedHashMap<>(rows));
  }

  private static SourceChecks.Row row(boolean quarantined) {
    return new SourceChecks.Row("name.pdf", List.of(0, 100), quarantined);
  }

  private static StoredChunk stored(String documentId, String label, int start, double score) {
    Map<String, Object> metadata = label == null ? Map.of() : Map.of("sensitivity_label", label);
    return new StoredChunk(
        new Chunk(documentId + "-chunk", documentId, 0, start, start + 1, "text", metadata), score);
  }
}

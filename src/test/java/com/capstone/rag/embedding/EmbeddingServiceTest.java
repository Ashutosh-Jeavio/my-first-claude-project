package com.capstone.rag.embedding;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.capstone.rag.chunking.Chunk;
import com.capstone.rag.config.RagProperties;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.embedding.Embedding;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.embedding.EmbeddingRequest;
import org.springframework.ai.embedding.EmbeddingResponse;

class EmbeddingServiceTest {

  private final EmbeddingModel model = mock(EmbeddingModel.class);
  private final List<Duration> slept = new ArrayList<>();

  private EmbeddingService service(int maxInputs, int maxTokens) {
    var embedding =
        new RagProperties.Embedding(
            "voyage-ai",
            "voyage-3.5",
            1024,
            new RagProperties.Batch(maxInputs, maxTokens),
            new RagProperties.Retry(3, Duration.ofSeconds(1)));
    return new EmbeddingService(
        model, new RagProperties(new RagProperties.Chunking(512, 50), embedding), slept::add);
  }

  @Test
  void batchesByCountAndKeepsOrder() {
    respond();
    List<EmbeddedChunk> result = service(2, 100_000).embed(chunks("a", "b", "c", "d", "e"));
    assertThat(result).extracting(e -> e.chunk().text()).containsExactly("a", "b", "c", "d", "e");
    ArgumentCaptor<EmbeddingRequest> requests = ArgumentCaptor.forClass(EmbeddingRequest.class);
    verify(model, times(3)).call(requests.capture());
    assertThat(requests.getAllValues())
        .allSatisfy(r ->
            assertThat(((VoyageEmbeddingOptions) r.getOptions()).inputType())
                .isEqualTo(VoyageEmbeddingOptions.InputType.DOCUMENT));
  }

  @Test
  void theTokenCapSplitsABatch() {
    respond();
    service(128, 3).embed(chunks("one two three", "four five six"));
    verify(model, times(2)).call(any());
  }

  @Test
  void anEmptyListMakesNoCall() {
    assertThat(service(128, 100).embed(List.of())).isEmpty();
    verifyNoInteractions(model);
  }

  @Test
  void transientFailuresAreRetriedWithBackoff() {
    when(model.call(any()))
        .thenThrow(transientFailure())
        .thenThrow(transientFailure())
        .thenAnswer(i -> response(i.getArgument(0)));
    assertThat(service(128, 100).embed(chunks("a"))).hasSize(1);
    assertThat(slept).hasSize(2);
    assertThat(slept.get(0)).isBetween(Duration.ofMillis(1000), Duration.ofMillis(1250));
    assertThat(slept.get(1)).isBetween(Duration.ofMillis(2000), Duration.ofMillis(2250));
  }

  @Test
  void givesUpAfterThreeRetries() {
    when(model.call(any())).thenThrow(transientFailure());
    assertThatThrownBy(() -> service(128, 100).embed(chunks("a")))
        .isInstanceOf(VoyageEmbeddingException.class);
    verify(model, times(4)).call(any());
  }

  @Test
  void permanentFailuresAreNotRetried() {
    when(model.call(any())).thenThrow(new VoyageEmbeddingException("status 400"));
    assertThatThrownBy(() -> service(128, 100).embed(chunks("a")))
        .isInstanceOf(VoyageEmbeddingException.class);
    verify(model, times(1)).call(any());
  }

  @Test
  void aShortResponseFailsWithoutAPartialResult() {
    when(model.call(any())).thenReturn(new EmbeddingResponse(List.of()));
    assertThatThrownBy(() -> service(128, 100).embed(chunks("a")))
        .isInstanceOf(VoyageEmbeddingException.class);
  }

  private void respond() {
    when(model.call(any())).thenAnswer(i -> response(i.getArgument(0)));
  }

  private static EmbeddingResponse response(EmbeddingRequest request) {
    return new EmbeddingResponse(
        IntStream.range(0, request.getInstructions().size())
            .mapToObj(index -> new Embedding(new float[1024], index))
            .toList());
  }

  private static VoyageEmbeddingException transientFailure() {
    return new VoyageEmbeddingException("status 429", null, true);
  }

  private static List<Chunk> chunks(String... texts) {
    return IntStream.range(0, texts.length)
        .mapToObj(i -> new Chunk("id-" + i, "doc", i, 0, texts[i].length(), texts[i], Map.of()))
        .toList();
  }
}

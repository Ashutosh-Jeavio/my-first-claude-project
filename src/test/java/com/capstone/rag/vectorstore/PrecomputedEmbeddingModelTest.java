package com.capstone.rag.vectorstore;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.ai.document.Document;

class PrecomputedEmbeddingModelTest {

  private final PrecomputedEmbeddingModel model =
      new PrecomputedEmbeddingModel(Map.of("known", new float[] {1f}), 1);

  @Test
  void returnsVectorsByDocumentId() {
    Document known = Document.builder().id("known").text("t").build();
    assertThat(model.embed(List.of(known), null, null)).containsExactly(new float[] {1f});
    assertThat(model.dimensions()).isEqualTo(1);
  }

  @Test
  void neverEmbedsAnythingElse() {
    Document other = Document.builder().id("other").text("t").build();
    assertThatThrownBy(() -> model.embed(List.of(other), null, null))
        .isInstanceOf(IllegalStateException.class);
    assertThatThrownBy(() -> model.embed("text")).isInstanceOf(IllegalStateException.class);
    assertThatThrownBy(() -> model.embed(other)).isInstanceOf(IllegalStateException.class);
  }
}

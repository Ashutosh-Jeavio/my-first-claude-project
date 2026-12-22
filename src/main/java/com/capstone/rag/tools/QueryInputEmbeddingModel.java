package com.capstone.rag.tools;

import com.capstone.rag.embedding.VoyageEmbeddingOptions;
import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.embedding.EmbeddingRequest;
import org.springframework.ai.embedding.EmbeddingResponse;

/**
 * Forwards every call with Voyage's {@code query} input type. Spring AI's {@code PgVectorStore}
 * embeds the search text with default options, which would send {@code document}.
 */
final class QueryInputEmbeddingModel implements EmbeddingModel {

  private final EmbeddingModel delegate;

  QueryInputEmbeddingModel(EmbeddingModel delegate) {
    this.delegate = delegate;
  }

  @Override
  public EmbeddingResponse call(EmbeddingRequest request) {
    return delegate.call(
        new EmbeddingRequest(request.getInstructions(), VoyageEmbeddingOptions.query()));
  }

  @Override
  public float[] embed(Document document) {
    return embed(document.getText());
  }

  @Override
  public int dimensions() {
    return delegate.dimensions();
  }
}

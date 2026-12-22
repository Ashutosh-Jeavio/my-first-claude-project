package com.capstone.rag.vectorstore;

import java.util.List;
import java.util.Map;
import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.BatchingStrategy;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.embedding.EmbeddingOptions;
import org.springframework.ai.embedding.EmbeddingRequest;
import org.springframework.ai.embedding.EmbeddingResponse;

/**
 * Hands {@code PgVectorStore} the vectors that were already computed. It is a lookup: it never
 * calls an embedding service.
 */
class PrecomputedEmbeddingModel implements EmbeddingModel {

  private static final String LOOKUP_ONLY = "Only precomputed vectors can be returned";

  private final Map<String, float[]> vectorsById;
  private final int dimensions;

  PrecomputedEmbeddingModel(Map<String, float[]> vectorsById, int dimensions) {
    this.vectorsById = Map.copyOf(vectorsById);
    this.dimensions = dimensions;
  }

  /** A model that answers a search with the query vector that was already computed. */
  static PrecomputedEmbeddingModel forQuery(float[] vector, int dimensions) {
    return new PrecomputedEmbeddingModel(Map.of(), dimensions) {
      @Override
      public float[] embed(String text) {
        return vector.clone();
      }
    };
  }

  @Override
  public List<float[]> embed(
      List<Document> documents, EmbeddingOptions options, BatchingStrategy batchingStrategy) {
    return documents.stream().map(this::vectorOf).toList();
  }

  @Override
  public float[] embed(Document document) {
    throw new IllegalStateException(LOOKUP_ONLY);
  }

  @Override
  public EmbeddingResponse call(EmbeddingRequest request) {
    throw new IllegalStateException(LOOKUP_ONLY);
  }

  @Override
  public int dimensions() {
    return dimensions;
  }

  private float[] vectorOf(Document document) {
    float[] vector = vectorsById.get(document.getId());
    if (vector == null) {
      throw new IllegalStateException(LOOKUP_ONLY);
    }
    return vector;
  }
}

package com.capstone.rag.support;

import com.capstone.rag.embedding.VoyageEmbeddingException;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.stream.IntStream;
import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.AbstractEmbeddingModel;
import org.springframework.ai.embedding.Embedding;
import org.springframework.ai.embedding.EmbeddingOptions;
import org.springframework.ai.embedding.EmbeddingRequest;
import org.springframework.ai.embedding.EmbeddingResponse;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

/** Replaces Voyage with deterministic vectors, so no test calls the real service. */
@TestConfiguration(proxyBeanMethods = false)
public class FakeEmbeddingConfig {

  @Bean
  @Primary
  FakeEmbeddingModel fakeEmbeddingModel() {
    return new FakeEmbeddingModel();
  }

  public static class FakeEmbeddingModel extends AbstractEmbeddingModel {

    private static final int DIMENSIONS = 1024;

    private final List<EmbeddingOptions> recordedOptions = new ArrayList<>();
    private boolean failing;
    private Function<String, float[]> vectors = FakeEmbeddingModel::vector;

    @Override
    public EmbeddingResponse call(EmbeddingRequest request) {
      recordedOptions.add(request.getOptions());
      if (failing) {
        throw new VoyageEmbeddingException("boom");
      }
      List<String> texts = request.getInstructions();
      return new EmbeddingResponse(
          IntStream.range(0, texts.size())
              .mapToObj(index -> new Embedding(vectors.apply(texts.get(index)), index))
              .toList());
    }

    @Override
    public float[] embed(Document document) {
      return embed(document.getText());
    }

    @Override
    public int dimensions() {
      return DIMENSIONS;
    }

    public List<EmbeddingOptions> recordedOptions() {
      return recordedOptions;
    }

    public void failNextCalls(boolean value) {
      failing = value;
    }

    public void vectorsBy(Function<String, float[]> byText) {
      vectors = byText;
    }

    public void reset() {
      recordedOptions.clear();
      failing = false;
      vectors = FakeEmbeddingModel::vector;
    }

    private static float[] vector(String text) {
      float[] vector = new float[DIMENSIONS];
      for (int index = 0; index < DIMENSIONS; index++) {
        vector[index] = (float) Math.sin(text.hashCode() + (double) index);
      }
      return vector;
    }
  }
}

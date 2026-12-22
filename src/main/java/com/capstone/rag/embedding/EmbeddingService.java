package com.capstone.rag.embedding;

import com.capstone.rag.chunking.Chunk;
import com.capstone.rag.config.RagProperties;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.IntStream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.embedding.EmbeddingRequest;
import org.springframework.ai.embedding.EmbeddingResponse;
import org.springframework.ai.tokenizer.JTokkitTokenCountEstimator;
import org.springframework.ai.tokenizer.TokenCountEstimator;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/** Embeds chunks as documents, in capped batches, retrying transient failures. */
@Component
public class EmbeddingService implements ChunkEmbedder {

  private static final Logger LOG = LoggerFactory.getLogger(EmbeddingService.class);
  private static final int JITTER_DIVISOR = 4;

  private final EmbeddingModel model;
  private final RagProperties.Embedding settings;
  private final Sleeper sleeper;
  private final TokenCountEstimator tokens = new JTokkitTokenCountEstimator();

  @Autowired
  public EmbeddingService(EmbeddingModel model, RagProperties properties) {
    this(model, properties, Thread::sleep);
  }

  EmbeddingService(EmbeddingModel model, RagProperties properties, Sleeper sleeper) {
    this.model = model;
    this.settings = properties.embedding();
    this.sleeper = sleeper;
  }

  @Override
  public List<EmbeddedChunk> embed(List<Chunk> chunks) {
    List<EmbeddedChunk> embedded = new ArrayList<>();
    batches(chunks).forEach(batch -> embedded.addAll(embedBatch(batch)));
    return embedded;
  }

  private List<List<Chunk>> batches(List<Chunk> chunks) {
    List<List<Chunk>> batches = new ArrayList<>();
    List<Chunk> batch = new ArrayList<>();
    int batchTokens = 0;
    for (Chunk chunk : chunks) {
      int size = tokens.estimate(chunk.text());
      boolean full =
          batch.size() >= settings.batch().maxInputs()
              || batchTokens + size > settings.batch().maxTokens();
      if (full && !batch.isEmpty()) {
        batches.add(batch);
        batch = new ArrayList<>();
        batchTokens = 0;
      }
      batch.add(chunk);
      batchTokens += size;
    }
    if (!batch.isEmpty()) {
      batches.add(batch);
    }
    return batches;
  }

  private List<EmbeddedChunk> embedBatch(List<Chunk> batch) {
    EmbeddingResponse response =
        callWithRetries(
            new EmbeddingRequest(
                batch.stream().map(Chunk::text).toList(), VoyageEmbeddingOptions.document()));
    if (response.getResults().size() != batch.size()) {
      throw new VoyageEmbeddingException(
          "Voyage returned the wrong number of embeddings, expected " + batch.size());
    }
    return IntStream.range(0, batch.size())
        .mapToObj(i -> embedded(batch.get(i), response.getResults().get(i).getOutput()))
        .toList();
  }

  private EmbeddedChunk embedded(Chunk chunk, float[] vector) {
    if (vector == null || vector.length != settings.dimensions()) {
      throw new VoyageEmbeddingException(
          "Voyage returned a vector that does not have " + settings.dimensions() + " dimensions");
    }
    return new EmbeddedChunk(chunk, vector);
  }

  private EmbeddingResponse callWithRetries(EmbeddingRequest request) {
    int retry = 0;
    while (true) {
      try {
        return model.call(request);
      } catch (VoyageEmbeddingException failure) {
        if (!failure.isRetryable() || retry >= settings.retry().maxAttempts()) {
          throw failure;
        }
        retry++;
        LOG.warn("Embedding request failed, retry attempt {}", retry);
        pause(retry);
      }
    }
  }

  private void pause(int retry) {
    Duration first = settings.retry().initialBackoff();
    long jitter = ThreadLocalRandom.current().nextLong(first.toMillis() / JITTER_DIVISOR + 1);
    try {
      sleeper.sleep(first.multipliedBy(1L << (retry - 1)).plusMillis(jitter));
    } catch (InterruptedException interrupted) {
      Thread.currentThread().interrupt();
      throw new VoyageEmbeddingException("Interrupted while waiting to retry");
    }
  }
}

package com.capstone.rag.retrieval;

import com.capstone.rag.chunking.Chunk;
import com.capstone.rag.chunking.PageNumbers;
import com.capstone.rag.config.CallerIdentity;
import com.capstone.rag.config.SensitivityLabel;
import com.capstone.rag.queryembedding.QueryEmbedder;
import com.capstone.rag.vectorstore.ChunkStore;
import com.capstone.rag.vectorstore.RetrievalQuery;
import com.capstone.rag.vectorstore.StoredChunk;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

/** Spec 06: filtered search, then the re-checks the search can't make (RAG-15, RAG-17). */
@Service
public class RetrievalService implements Retriever {

  private static final Logger SECURITY = LoggerFactory.getLogger("SECURITY");

  private final QueryEmbedder embedder;
  private final ChunkStore store;
  private final SourceChecks checks;
  private final RateLimiter limiter;

  RetrievalService(
      QueryEmbedder embedder, ChunkStore store, SourceChecks checks, RateLimiter limiter) {
    this.embedder = embedder;
    this.store = store;
    this.checks = checks;
    this.limiter = limiter;
  }

  @Override
  public RetrievalResult retrieve(RetrievalRequest request) {
    requireComplete(request);
    CallerIdentity caller = request.caller();
    acquire(caller);
    float[] vector = embedder.embed(request.question());
    List<StoredChunk> found =
        store.search(
            new RetrievalQuery(
                vector,
                request.settings().topK(),
                request.settings().similarityThreshold(),
                caller.tenantId(),
                caller.clearance().allowedUpTo(),
                caller.roles()));
    return found.isEmpty() ? RetrievalResult.empty() : reChecked(found, caller);
  }

  private void acquire(CallerIdentity caller) {
    try {
      limiter.acquire(caller);
    } catch (RateLimitExceededException refused) {
      SECURITY.warn(
          "event=rate_limited outcome=refused rule=RAG-21 retryAfterSeconds={}",
          refused.retryAfterSeconds());
      throw refused;
    }
  }

  private RetrievalResult reChecked(List<StoredChunk> found, CallerIdentity caller) {
    Map<String, SourceChecks.Row> rows =
        checks.load(found.stream().map(f -> f.chunk().documentId()).distinct().toList());
    List<RetrievedChunk> kept = new ArrayList<>();
    List<ScoredRef> retrieved = new ArrayList<>();
    List<DroppedRef> dropped = new ArrayList<>();
    for (StoredChunk stored : found) {
      Chunk chunk = stored.chunk();
      retrieved.add(new ScoredRef(chunk.chunkId(), chunk.documentId(), stored.score()));
      SourceChecks.Row row = rows.get(chunk.documentId());
      String reason = reasonToDrop(chunk, row, caller.clearance());
      if (reason == null) {
        SourceRef source =
            new SourceRef(
                chunk.documentId(),
                row.displayName(),
                PageNumbers.pageAt(row.pageStarts(), chunk.startOffset()));
        kept.add(new RetrievedChunk(chunk, stored.score(), source));
      } else {
        dropped.add(new DroppedRef(chunk.chunkId(), reason));
      }
    }
    return new RetrievalResult(List.copyOf(kept), List.copyOf(retrieved), List.copyOf(dropped));
  }

  // A missing or unknown label counts as above every clearance.
  private static String reasonToDrop(
      Chunk chunk, SourceChecks.Row row, SensitivityLabel clearance) {
    if (row == null) {
      return "no_source_record";
    }
    if (row.quarantined()) {
      return "quarantined";
    }
    boolean cleared =
        chunk.metadata().get("sensitivity_label") instanceof String label
            && SensitivityLabel.fromValue(label)
                .filter(value -> value.compareTo(clearance) <= 0)
                .isPresent();
    return cleared ? null : "above_clearance";
  }

  private static void requireComplete(RetrievalRequest request) {
    CallerIdentity caller = request.caller();
    if (caller == null
        || !StringUtils.hasText(caller.tenantId())
        || caller.clearance() == null
        || caller.roles().isEmpty()
        || request.settings().topK() < 1) {
      throw new IllegalArgumentException("Retrieval needs a caller, its access and a top-k");
    }
  }
}

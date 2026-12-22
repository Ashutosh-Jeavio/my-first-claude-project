package com.capstone.rag.retrieval;

import java.util.List;

/**
 * The chunks to use, in score order, plus everything the search returned and what the re-checks
 * removed, for the audit (RAG-23).
 */
public record RetrievalResult(
    List<RetrievedChunk> chunks, List<ScoredRef> retrieved, List<DroppedRef> dropped) {

  /** A search that returned nothing, or never ran. */
  public static RetrievalResult empty() {
    return new RetrievalResult(List.of(), List.of(), List.of());
  }
}

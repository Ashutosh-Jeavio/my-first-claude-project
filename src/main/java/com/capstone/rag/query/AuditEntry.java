package com.capstone.rag.query;

import com.capstone.rag.config.CallerIdentity;
import com.capstone.rag.contextbuilder.ContextEntry;
import com.capstone.rag.retrieval.RetrievalResult;
import com.capstone.rag.retrieval.RetrievalSettings;
import java.util.List;
import java.util.UUID;

/** What one question did. The question and IDs are hashed before they are stored. */
public record AuditEntry(
    UUID requestId,
    String question,
    CallerIdentity caller,
    RetrievalSettings settings,
    RetrievalResult retrieval,
    List<ContextEntry> injected,
    Outcome outcome,
    long latencyMs) {

  // The question and caller are left out so a logged entry never carries them.
  @Override
  public String toString() {
    return "AuditEntry[requestId=" + requestId + ", outcome=" + outcome + "]";
  }
}

package com.capstone.rag.ingestion;

import java.util.List;

/** One row of {@code source_documents}. */
record SourceRecord(
    String documentId,
    String connectorId,
    String displayName,
    String contentType,
    List<Integer> pageStarts,
    String documentHash) {

  // The name is left out so a logged record never carries a file name.
  @Override
  public String toString() {
    return "SourceRecord[documentId=" + documentId + "]";
  }
}

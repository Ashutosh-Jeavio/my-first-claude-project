package com.capstone.rag.retrieval;

/** Where a chunk came from. {@code page} is null for a format without pages. */
public record SourceRef(String documentId, String documentName, Integer page) {

  // The name is left out so a logged reference never carries a file name.
  @Override
  public String toString() {
    return "SourceRef[documentId=" + documentId + ", page=" + page + "]";
  }
}

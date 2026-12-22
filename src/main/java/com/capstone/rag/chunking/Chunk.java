package com.capstone.rag.chunking;

import java.util.Map;

/** A piece of a document; {@code [startOffset, endOffset)} are positions in the redacted text. */
public record Chunk(
    String chunkId,
    String documentId,
    int ordinal,
    int startOffset,
    int endOffset,
    String text,
    Map<String, Object> metadata) {

  // The text is left out so a logged chunk never carries document content.
  @Override
  public String toString() {
    return "Chunk[documentId=" + documentId + ", ordinal=" + ordinal + "]";
  }
}

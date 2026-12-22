package com.capstone.rag.documentloader;

import java.util.List;
import java.util.Map;

/**
 * A screened document: redacted text, access tags and what the load found. {@code pageStarts} index
 * {@code text} and are empty for a format without pages.
 */
public record LoadedDocument(
    String documentId,
    String text,
    Map<String, Object> metadata,
    LoadReport report,
    String displayName,
    List<Integer> pageStarts) {

  // The text is left out so a logged document never carries its content.
  @Override
  public String toString() {
    return "LoadedDocument[documentId=" + documentId + "]";
  }
}

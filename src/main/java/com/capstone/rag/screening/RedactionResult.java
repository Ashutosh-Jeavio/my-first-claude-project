package com.capstone.rag.screening;

import java.util.Map;

/** The redacted text and how many values of each {@link EntityType} were replaced. */
public record RedactionResult(String text, Map<String, Integer> counts) {

  // The text is left out so a logged result never carries document content.
  @Override
  public String toString() {
    return "RedactionResult[counts=" + counts + "]";
  }
}

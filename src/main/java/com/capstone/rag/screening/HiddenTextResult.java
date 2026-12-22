package com.capstone.rag.screening;

import java.util.Set;

/**
 * What was hidden in a document. {@code metadataLayerText} is the PDF info dictionary and XMP: it
 * is scanned, but is not itself hidden text.
 */
public record HiddenTextResult(Set<String> kinds, String hiddenText, String metadataLayerText) {

  public boolean found() {
    return !kinds.isEmpty();
  }

  // Document content stays out of logs.
  @Override
  public String toString() {
    return "HiddenTextResult[kinds=" + kinds + "]";
  }
}

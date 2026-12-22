package com.capstone.rag.screening;

import java.io.IOException;
import java.util.Set;
import java.util.TreeSet;

/** Reads one format and reports what it hides. */
interface FormatInspector {

  DocumentFormat format();

  Findings inspect(byte[] content) throws IOException;

  /** {@code allText} is every text and metadata value the inspector read. */
  record Findings(Set<String> kinds, String hiddenText, String allText, String metadataLayerText) {}

  /** Gathers text while an inspector walks a document. */
  final class Collector {

    private final Set<String> kinds = new TreeSet<>();
    private final StringBuilder hidden = new StringBuilder();
    private final StringBuilder all = new StringBuilder();

    void read(String text) {
      if (text != null) {
        all.append(text).append('\n');
      }
    }

    void hidden(String kind, String text) {
      kinds.add(kind);
      hidden.append(text).append('\n');
    }

    Findings findings(String metadataLayerText) {
      return new Findings(kinds, hidden.toString(), all.toString(), metadataLayerText);
    }
  }
}

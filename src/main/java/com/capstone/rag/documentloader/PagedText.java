package com.capstone.rag.documentloader;

import java.util.ArrayList;
import java.util.List;
import java.util.function.UnaryOperator;

/** Extracted text with the offset at which each page or slide starts. */
record PagedText(String text, List<Integer> pageStarts) {

  /** A document with no pages. */
  static PagedText unpaged(String text) {
    return new PagedText(text, List.of());
  }

  /** Joins cleaned pages with a newline, so starts keep increasing even across blank pages. */
  static PagedText join(List<String> pages, UnaryOperator<String> clean) {
    StringBuilder text = new StringBuilder();
    List<Integer> starts = new ArrayList<>();
    for (String page : pages) {
      if (!starts.isEmpty()) {
        text.append('\n');
      }
      starts.add(text.length());
      text.append(clean.apply(page).strip());
    }
    return new PagedText(text.toString(), List.copyOf(starts));
  }
}

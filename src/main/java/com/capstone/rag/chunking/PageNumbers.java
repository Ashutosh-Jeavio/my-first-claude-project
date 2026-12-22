package com.capstone.rag.chunking;

import java.util.List;

/** Which page a position in a document's text is on. */
public final class PageNumbers {

  private PageNumbers() {}

  /** The last page starting at or before {@code offset}, from 1; null without pages. */
  public static Integer pageAt(List<Integer> pageStarts, int offset) {
    if (pageStarts == null || pageStarts.isEmpty()) {
      return null;
    }
    int page = 1;
    while (page < pageStarts.size() && pageStarts.get(page) <= offset) {
      page++;
    }
    return page;
  }
}

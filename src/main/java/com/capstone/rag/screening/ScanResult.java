package com.capstone.rag.screening;

import java.util.Set;

/** What a scan found: counts and categories only, never the matched text. */
public record ScanResult(
    Set<String> categories, int strongMatches, int weakTokenCount, int tokenCount) {

  public boolean isStrongMatch() {
    return strongMatches > 0;
  }

  public double weakDensity() {
    return tokenCount == 0 ? 0 : (double) weakTokenCount / tokenCount;
  }
}

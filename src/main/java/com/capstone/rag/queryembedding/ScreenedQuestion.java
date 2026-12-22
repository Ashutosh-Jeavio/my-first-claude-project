package com.capstone.rag.queryembedding;

import java.util.Map;

/** A question safe to use: its redacted text and how many values of each type were replaced. */
public record ScreenedQuestion(String text, Map<String, Integer> redactions) {

  // The text is left out so a logged question never carries what was asked.
  @Override
  public String toString() {
    return "ScreenedQuestion[redactions=" + redactions + "]";
  }
}

package com.capstone.rag.contextbuilder;

import java.util.List;

/** The data block and what each of its numbers points to. */
public record BuiltContext(List<ContextEntry> entries, String dataBlock, int tokenCount) {

  public static BuiltContext empty() {
    return new BuiltContext(List.of(), "", 0);
  }

  // The block is left out so a logged context never carries document content.
  @Override
  public String toString() {
    return "BuiltContext[entries=" + entries.size() + ", tokenCount=" + tokenCount + "]";
  }
}

package com.capstone.rag.chunking;

import com.capstone.rag.config.RagProperties;
import com.capstone.rag.screening.InjectionScanner;

/** A real chunker with a chosen size and overlap, for tests in other packages. */
public final class TestChunkers {

  private TestChunkers() {}

  public static Chunker chunker(int size, int overlap) {
    InjectionScanner scanner = new InjectionScanner();
    // Only the chunking settings are read by the chunker.
    RagProperties properties = new RagProperties(new RagProperties.Chunking(size, overlap), null);
    return new ChunkingService(properties, scanner, new ChunkScreener(scanner));
  }
}

package com.capstone.rag.embedding;

import com.capstone.rag.chunking.Chunk;

/** A chunk with its vector. */
public record EmbeddedChunk(Chunk chunk, float[] vector) {

  // Vectors are as sensitive as their source text (DATA-13), so they are never printed.
  @Override
  public String toString() {
    return "EmbeddedChunk[" + chunk + "]";
  }
}

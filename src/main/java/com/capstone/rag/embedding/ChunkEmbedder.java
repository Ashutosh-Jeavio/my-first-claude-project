package com.capstone.rag.embedding;

import com.capstone.rag.chunking.Chunk;
import java.util.List;

/** Turns chunks into vectors, in input order. */
public interface ChunkEmbedder {

  List<EmbeddedChunk> embed(List<Chunk> chunks);
}

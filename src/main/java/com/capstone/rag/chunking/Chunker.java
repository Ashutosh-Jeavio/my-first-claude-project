package com.capstone.rag.chunking;

import com.capstone.rag.documentloader.LoadedDocument;

/** Splits a loaded document and screens the pieces. */
public interface Chunker {

  ChunkingResult chunk(LoadedDocument document);
}

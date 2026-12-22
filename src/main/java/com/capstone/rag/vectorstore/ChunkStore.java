package com.capstone.rag.vectorstore;

import com.capstone.rag.embedding.EmbeddedChunk;
import java.util.List;

/** The write side of the vector store. Search arrives with the retrieval component. */
public interface ChunkStore {

  void save(List<EmbeddedChunk> chunks);

  void deleteByDocument(String documentId);
}

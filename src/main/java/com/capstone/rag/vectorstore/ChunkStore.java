package com.capstone.rag.vectorstore;

import com.capstone.rag.embedding.EmbeddedChunk;
import java.util.List;

/** The vector store: writes by document, and filtered similarity search. */
public interface ChunkStore {

  void save(List<EmbeddedChunk> chunks);

  void deleteByDocument(String documentId);

  /** The closest chunks the filters allow, highest similarity first. */
  List<StoredChunk> search(RetrievalQuery query);
}

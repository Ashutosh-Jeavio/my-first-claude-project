package com.capstone.rag.retrieval;

/** Finds the chunks a caller may see. */
public interface Retriever {

  RetrievalResult retrieve(RetrievalRequest request);
}

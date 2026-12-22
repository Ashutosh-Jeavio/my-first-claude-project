package com.capstone.rag.embedding;

/** A Voyage AI call failed. Messages never hold the API key or a request or response body. */
public class VoyageEmbeddingException extends RuntimeException {

  public VoyageEmbeddingException(String message) {
    super(message);
  }

  public VoyageEmbeddingException(String message, Throwable cause) {
    super(message, cause);
  }
}

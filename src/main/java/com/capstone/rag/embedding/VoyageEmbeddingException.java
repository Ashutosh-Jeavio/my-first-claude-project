package com.capstone.rag.embedding;

/** A Voyage AI call failed. Messages never hold the API key or a request or response body. */
public class VoyageEmbeddingException extends RuntimeException {

  private final boolean retryable;

  public VoyageEmbeddingException(String message) {
    this(message, null, false);
  }

  public VoyageEmbeddingException(String message, Throwable cause) {
    this(message, cause, false);
  }

  public VoyageEmbeddingException(String message, Throwable cause, boolean retryable) {
    super(message, cause);
    this.retryable = retryable;
  }

  /** Whether trying again can help: a timeout, a rate limit or a server error. */
  public boolean isRetryable() {
    return retryable;
  }
}

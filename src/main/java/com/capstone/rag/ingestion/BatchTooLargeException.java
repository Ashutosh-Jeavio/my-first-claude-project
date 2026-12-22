package com.capstone.rag.ingestion;

/** A batch over the limit is refused whole, before any work. */
public class BatchTooLargeException extends RuntimeException {

  public BatchTooLargeException(int size, int limit) {
    super("A batch of " + size + " documents is over the limit of " + limit);
  }
}

package com.capstone.rag.queryembedding;

/** The question is blank or too long. */
public class InvalidQueryException extends RuntimeException {

  public enum Reason {
    BLANK,
    TOO_LONG
  }

  private final Reason reason;

  public InvalidQueryException(Reason reason) {
    super("The question is not valid: " + reason);
    this.reason = reason;
  }

  public Reason reason() {
    return reason;
  }
}

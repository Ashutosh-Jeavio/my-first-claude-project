package com.capstone.rag.generation;

/** The output would have revealed the hidden instructions or a secret (PI-24, DATA-27). */
public class AnswerWithheldException extends RuntimeException {

  public enum Reason {
    CANARY,
    SECRET
  }

  private final Reason reason;

  public AnswerWithheldException(Reason reason) {
    super("The answer was withheld: " + reason);
    this.reason = reason;
  }

  public Reason reason() {
    return reason;
  }
}

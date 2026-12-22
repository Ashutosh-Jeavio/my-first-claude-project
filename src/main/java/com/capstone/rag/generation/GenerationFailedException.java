package com.capstone.rag.generation;

/** The model failed, timed out or replied with nothing. It never carries the provider's message. */
public class GenerationFailedException extends RuntimeException {

  public GenerationFailedException() {
    super("The model did not produce an answer");
  }
}

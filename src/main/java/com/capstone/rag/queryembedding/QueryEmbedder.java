package com.capstone.rag.queryembedding;

/** Screens a question, then embeds it. */
public interface QueryEmbedder {

  /**
   * Validates, scans for injection and redacts.
   *
   * @throws InvalidQueryException when the question is blank or too long
   * @throws InjectionDetectedException when it tries to manipulate the model
   */
  ScreenedQuestion screen(String question);

  float[] embed(ScreenedQuestion question);
}

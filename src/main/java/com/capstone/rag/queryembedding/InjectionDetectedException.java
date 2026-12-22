package com.capstone.rag.queryembedding;

/** The question matched a strong injection signature (RAG-20). The message never quotes it. */
public class InjectionDetectedException extends RuntimeException {

  public InjectionDetectedException() {
    super("The question was refused");
  }
}

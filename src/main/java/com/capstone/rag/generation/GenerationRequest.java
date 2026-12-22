package com.capstone.rag.generation;

import com.capstone.rag.contextbuilder.BuiltContext;

public record GenerationRequest(String question, BuiltContext context) {

  // The question is left out so a logged request never carries it.
  @Override
  public String toString() {
    return "GenerationRequest[context=" + context + "]";
  }
}

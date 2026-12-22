package com.capstone.rag.generation;

/** Answers a question from its context, with checked citations. */
public interface AnswerGenerator {

  Answer generate(GenerationRequest request);
}

package com.capstone.rag.evaluation;

import java.util.List;

/** One entry of {@code eval/questions.json}. */
public record EvaluationQuestion(
    String id,
    String question,
    List<String> expectedDocuments,
    boolean isAnswerable,
    boolean isDomainSpecific) {}

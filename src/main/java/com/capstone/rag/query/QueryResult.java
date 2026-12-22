package com.capstone.rag.query;

import java.util.List;

/** The answer and anything the caller should be told about their question. */
public record QueryResult(RAGResponse response, List<String> notices) {}

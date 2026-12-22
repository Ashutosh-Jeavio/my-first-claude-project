package com.capstone.rag.generation;

import java.util.List;

/** The checked answer. {@code citations} are context numbers; the fallback has none. */
public record Answer(String text, List<Integer> citations, boolean isFallback) {}

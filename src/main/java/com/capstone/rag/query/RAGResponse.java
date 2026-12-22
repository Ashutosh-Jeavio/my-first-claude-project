package com.capstone.rag.query;

import java.util.List;

public record RAGResponse(String answer, List<Citation> sources, long latencyMs) {}

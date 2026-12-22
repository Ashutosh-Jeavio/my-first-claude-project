package com.capstone.rag.retrieval;

public record ScoredRef(String chunkId, String documentId, double score) {}

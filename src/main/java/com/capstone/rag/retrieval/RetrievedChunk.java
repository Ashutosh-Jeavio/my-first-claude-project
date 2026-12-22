package com.capstone.rag.retrieval;

import com.capstone.rag.chunking.Chunk;

public record RetrievedChunk(Chunk chunk, double score, SourceRef source) {}

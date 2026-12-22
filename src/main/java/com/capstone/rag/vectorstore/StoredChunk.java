package com.capstone.rag.vectorstore;

import com.capstone.rag.chunking.Chunk;

/** A stored chunk and its similarity to the query. */
public record StoredChunk(Chunk chunk, double score) {}

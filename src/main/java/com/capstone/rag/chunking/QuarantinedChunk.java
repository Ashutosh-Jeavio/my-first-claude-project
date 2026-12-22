package com.capstone.rag.chunking;

import java.util.Set;

/** A chunk kept out of the store, with the rules that flagged it (RAG-13). */
public record QuarantinedChunk(Chunk chunk, Set<String> ruleIds) {}

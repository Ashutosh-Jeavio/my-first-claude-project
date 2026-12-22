package com.capstone.rag.retrieval;

/** Reason: {@code no_source_record}, {@code quarantined} or {@code above_clearance}. */
public record DroppedRef(String chunkId, String reason) {}

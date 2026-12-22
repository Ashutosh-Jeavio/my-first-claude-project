package com.capstone.rag.ingestion;

import java.util.Map;

/** One ingestion audit record (RAG-05). {@code scanResults} holds counts, never values. */
record AuditEntry(
    String connectorId,
    String documentId,
    String documentHash,
    Decision decision,
    String reasonCode,
    Map<String, Object> scanResults,
    int storedChunks,
    int quarantinedChunks) {}

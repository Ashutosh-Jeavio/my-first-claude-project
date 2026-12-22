package com.capstone.rag.ingestion;

/** What happened to one source. */
public record DocumentOutcome(
    String documentId,
    String connectorId,
    Decision decision,
    String reasonCode,
    int storedChunks,
    int quarantinedChunks) {}

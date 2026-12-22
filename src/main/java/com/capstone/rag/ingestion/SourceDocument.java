package com.capstone.rag.ingestion;

/** Where a document came from; {@code sourcePath} is relative to the connector root. */
record SourceDocument(
    String documentId, String connectorId, String sourcePath, String documentHash) {}

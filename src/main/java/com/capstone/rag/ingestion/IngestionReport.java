package com.capstone.rag.ingestion;

import java.util.List;

/** One outcome per source, in input order. */
public record IngestionReport(List<DocumentOutcome> outcomes) {}

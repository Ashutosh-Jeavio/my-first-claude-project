package com.capstone.rag.ingestion;

/** What happened to a document. */
public enum Decision {
  ACCEPTED,
  REJECTED,
  QUARANTINED,
  FAILED
}

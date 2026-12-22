package com.capstone.rag.query;

/** How a question ended, as recorded in the audit. */
public enum Outcome {
  ANSWERED,
  NO_CONTEXT,
  NOT_GROUNDED,
  REJECTED,
  RATE_LIMITED,
  WITHHELD,
  FAILED
}

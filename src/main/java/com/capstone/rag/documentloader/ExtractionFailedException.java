package com.capstone.rag.documentloader;

/** No usable text came out. The parser's message is dropped, since it can quote content. */
public class ExtractionFailedException extends RuntimeException {

  public enum Reason {
    EXTRACTION_FAILED,
    EMPTY_TEXT
  }

  private final Reason reason;
  private final String documentHash;

  public ExtractionFailedException(Reason reason, String documentHash) {
    super(reason.name());
    this.reason = reason;
    this.documentHash = documentHash;
  }

  public String reasonCode() {
    return reason.name();
  }

  public String documentHash() {
    return documentHash;
  }
}

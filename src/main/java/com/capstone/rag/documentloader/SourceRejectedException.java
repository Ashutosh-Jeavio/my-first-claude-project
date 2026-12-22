package com.capstone.rag.documentloader;

/** The source isn't acceptable. The message is the reason code, never a path. */
public class SourceRejectedException extends RuntimeException {

  public enum Reason {
    CONNECTOR_NOT_ALLOWED,
    OUTSIDE_CONNECTOR_ROOT,
    FILE_NOT_FOUND,
    FILE_TOO_LARGE,
    CHECKSUM_MISMATCH,
    UNSUPPORTED_TYPE,
    TYPE_MISMATCH
  }

  private final Reason reason;
  private final String documentHash;

  public SourceRejectedException(Reason reason, String documentHash) {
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

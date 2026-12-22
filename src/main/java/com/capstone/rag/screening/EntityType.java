package com.capstone.rag.screening;

/** A kind of personal data or secret, with the typed marker that replaces it (DATA-23). */
public enum EntityType {
  EMAIL,
  PHONE,
  CREDIT_CARD,
  SSN,
  AADHAAR,
  PAN,
  PASSPORT,
  SECRET;

  public String marker() {
    return "[REDACTED:" + name() + "]";
  }
}

package com.capstone.rag.screening;

import java.util.Map;
import java.util.Set;

/** A document failed screening. Carries rule IDs and a reason code, never text (RAG-13). */
public class DocumentQuarantinedException extends RuntimeException {

  public enum Reason {
    HIDDEN_TEXT,
    INJECTION_IN_METADATA,
    INJECTION_IN_TEXT
  }

  private final transient Map<String, Integer> ruleMatches;
  private final String documentHash;
  private final Reason reason;

  public DocumentQuarantinedException(
      Reason reason, Map<String, Integer> ruleMatches, String documentHash) {
    super(reason.name());
    this.reason = reason;
    this.ruleMatches = Map.copyOf(ruleMatches);
    this.documentHash = documentHash;
  }

  public String reasonCode() {
    return reason.name();
  }

  public Set<String> ruleIds() {
    return ruleMatches.keySet();
  }

  public Map<String, Integer> ruleMatches() {
    return ruleMatches;
  }

  public String documentHash() {
    return documentHash;
  }
}

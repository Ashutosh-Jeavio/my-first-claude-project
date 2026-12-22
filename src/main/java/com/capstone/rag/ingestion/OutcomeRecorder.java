package com.capstone.rag.ingestion;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.event.Level;
import org.springframework.stereotype.Component;

/** Writes the audit row and the log line of each document: IDs, codes and counts only. */
@Component
class OutcomeRecorder {

  private static final Logger LOG = LoggerFactory.getLogger(OutcomeRecorder.class);

  private final IngestionAuditLog auditLog;

  OutcomeRecorder(IngestionAuditLog auditLog) {
    this.auditLog = auditLog;
  }

  DocumentOutcome record(AuditEntry entry) {
    try {
      auditLog.record(entry);
    } catch (RuntimeException failure) {
      LOG.error(
          "Audit write failed: document={} error={}",
          entry.documentId(),
          failure.getClass().getSimpleName());
    }
    log(entry);
    return new DocumentOutcome(
        entry.documentId(),
        entry.connectorId(),
        entry.decision(),
        entry.reasonCode(),
        entry.storedChunks(),
        entry.quarantinedChunks());
  }

  private static void log(AuditEntry entry) {
    Level level =
        switch (entry.decision()) {
          case ACCEPTED -> Level.INFO;
          case REJECTED, QUARANTINED -> Level.WARN;
          case FAILED -> Level.ERROR;
        };
    LOG.atLevel(level)
        .log(
            "Document ingested: document={} connector={} decision={} reason={} stored={}"
                + " quarantined={}",
            entry.documentId(),
            entry.connectorId(),
            entry.decision(),
            entry.reasonCode(),
            entry.storedChunks(),
            entry.quarantinedChunks());
  }
}

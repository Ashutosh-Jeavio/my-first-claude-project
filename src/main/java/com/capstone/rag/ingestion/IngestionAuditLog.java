package com.capstone.rag.ingestion;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Locale;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Writes audit rows in their own transaction, so a rolled-back write is still recorded. */
@Component
class IngestionAuditLog {

  private final JdbcTemplate jdbcTemplate;
  private final ObjectMapper objectMapper;

  IngestionAuditLog(JdbcTemplate jdbcTemplate, ObjectMapper objectMapper) {
    this.jdbcTemplate = jdbcTemplate;
    this.objectMapper = objectMapper;
  }

  @Transactional(propagation = Propagation.REQUIRES_NEW)
  public void record(AuditEntry entry) {
    jdbcTemplate.update(
        "insert into ingestion_audit_records (id, connector_id, document_id, document_hash,"
            + " decision, reason_code, scan_results, stored_chunk_count, quarantined_chunk_count)"
            + " values (?, ?, ?, ?, ?, ?, ?::jsonb, ?, ?)",
        UUID.randomUUID(),
        entry.connectorId(),
        entry.documentId(),
        entry.documentHash(),
        entry.decision().name().toLowerCase(Locale.ROOT),
        entry.reasonCode(),
        json(entry),
        entry.storedChunks(),
        entry.quarantinedChunks());
  }

  private String json(AuditEntry entry) {
    try {
      return objectMapper.writeValueAsString(entry.scanResults());
    } catch (JsonProcessingException failure) {
      throw new IllegalStateException("The scan results could not be written as JSON");
    }
  }
}

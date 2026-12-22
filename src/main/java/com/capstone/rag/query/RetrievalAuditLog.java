package com.capstone.rag.query;

import com.capstone.rag.config.KeyedHasher;
import com.capstone.rag.config.SensitivityLabel;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Writes {@code retrieval_audit_records}: keyed hashes, filters and IDs, never text (RAG-23). */
@Component
class RetrievalAuditLog {

  private static final String INSERT =
      "insert into retrieval_audit_records (id, request_id, query_hash, caller_hash, tenant_hash,"
          + " filters, retrieved, dropped, injected, outcome, latency_ms)"
          + " values (?, ?, ?, ?, ?, ?::jsonb, ?::jsonb, ?::jsonb, ?::jsonb, ?, ?)";

  private record Injected(int number, String chunkId, String documentId) {}

  private final JdbcTemplate jdbcTemplate;
  private final ObjectMapper objectMapper;
  private final KeyedHasher hasher;

  RetrievalAuditLog(JdbcTemplate jdbcTemplate, ObjectMapper objectMapper, KeyedHasher hasher) {
    this.jdbcTemplate = jdbcTemplate;
    this.objectMapper = objectMapper;
    this.hasher = hasher;
  }

  @Transactional(propagation = Propagation.REQUIRES_NEW)
  public void record(AuditEntry entry) {
    jdbcTemplate.update(
        INSERT,
        UUID.randomUUID(),
        entry.requestId(),
        hasher.hash(entry.question()),
        hasher.hash(entry.caller().callerId()),
        hasher.hash(entry.caller().tenantId()),
        json(filters(entry)),
        json(entry.retrieval().retrieved()),
        json(entry.retrieval().dropped()),
        json(injected(entry)),
        entry.outcome().name().toLowerCase(Locale.ROOT),
        entry.latencyMs());
  }

  private static Map<String, Object> filters(AuditEntry entry) {
    return Map.of(
        "allowedLabels",
        entry.caller().clearance().allowedUpTo().stream().map(SensitivityLabel::value).toList(),
        "roleCount",
        entry.caller().roles().size(),
        "topK",
        entry.settings().topK(),
        "similarityThreshold",
        entry.settings().similarityThreshold());
  }

  private static List<Injected> injected(AuditEntry entry) {
    return entry.injected().stream()
        .map(e -> new Injected(e.number(), e.chunkId(), e.documentId()))
        .toList();
  }

  private String json(Object value) {
    try {
      return objectMapper.writeValueAsString(value);
    } catch (JsonProcessingException failure) {
      throw new IllegalStateException("An audit value could not be written as JSON");
    }
  }
}

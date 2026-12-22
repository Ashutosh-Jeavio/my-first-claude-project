package com.capstone.rag.ingestion;

import static org.assertj.core.api.Assertions.assertThat;

import com.capstone.rag.support.IntegrationTest;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

@IntegrationTest
class IngestionRecordsIT {

  @Autowired private IngestionAuditLog auditLog;
  @Autowired private QuarantineRecords quarantine;
  @Autowired private JdbcTemplate jdbc;

  private final SourceDocument source =
      new SourceDocument("d".repeat(64), "handbook", "a.pdf", "h");

  @AfterEach
  void clean() {
    jdbc.update("delete from ingestion_audit_records");
    jdbc.update("delete from quarantined_items");
  }

  @Test
  void auditKeepsScanResultsAsJson() {
    auditLog.record(entry(Map.of("redactions", Map.of("EMAIL", 2))));
    assertThat(
            jdbc.queryForObject(
                "select scan_results->'redactions'->>'EMAIL' from ingestion_audit_records",
                String.class))
        .isEqualTo("2");
  }

  @Test
  void quarantineRowsAreReplacedPerDocument() {
    quarantine.replaceWithDocument(source, Set.of("RAG-08"));
    quarantine.replaceWithDocument(source, Set.of("RAG-06", "RAG-07"));
    assertThat(jdbc.queryForObject("select count(*) from quarantined_items", Integer.class))
        .isEqualTo(1);
    assertThat(jdbc.queryForObject("select scope from quarantined_items", String.class))
        .isEqualTo("document");
  }

  private AuditEntry entry(Map<String, Object> scanResults) {
    return new AuditEntry(
        "handbook", source.documentId(), "h", Decision.ACCEPTED, null, scanResults, 1, 0);
  }
}

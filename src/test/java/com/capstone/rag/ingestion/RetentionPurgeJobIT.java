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
class RetentionPurgeJobIT {

  @Autowired private IngestionAuditLog auditLog;
  @Autowired private QuarantineRecords quarantine;
  @Autowired private RetentionPurgeJob purgeJob;
  @Autowired private JdbcTemplate jdbc;

  private final SourceDocument source =
      new SourceDocument("d".repeat(64), "handbook", "a.pdf", "h");

  @AfterEach
  void clean() {
    jdbc.update("delete from ingestion_audit_records");
    jdbc.update("delete from quarantined_items");
    jdbc.update("delete from retrieval_audit_records");
  }

  @Test
  void rowsOlderThanNinetyDaysAreDeleted() {
    auditLog.record(entry(Map.of()));
    auditLog.record(entry(Map.of()));
    quarantine.replaceWithDocument(source, Set.of("RAG-08"));
    jdbc.update(
        "update ingestion_audit_records set created_at = now() - interval '91 days'"
            + " where id = (select id from ingestion_audit_records limit 1)");
    jdbc.update("update quarantined_items set created_at = now() - interval '89 days'");

    purgeJob.purge();

    assertThat(jdbc.queryForObject("select count(*) from ingestion_audit_records", Integer.class))
        .isEqualTo(1);
    assertThat(jdbc.queryForObject("select count(*) from quarantined_items", Integer.class))
        .isEqualTo(1);
  }

  @Test
  void retrievalAuditRowsOlderThanNinetyDaysAreDeleted() {
    insertRetrievalAudit("91 days");
    insertRetrievalAudit("89 days");

    purgeJob.purge();

    assertThat(jdbc.queryForObject("select count(*) from retrieval_audit_records", Integer.class))
        .isEqualTo(1);
  }

  private void insertRetrievalAudit(String age) {
    jdbc.update(
        "insert into retrieval_audit_records (id, request_id, query_hash, caller_hash,"
            + " tenant_hash, filters, outcome, latency_ms, created_at) values (gen_random_uuid(),"
            + " gen_random_uuid(), 'q', 'c', 't', '{}'::jsonb, 'answered', 1,"
            + " now() - ?::interval)",
        age);
  }

  private AuditEntry entry(Map<String, Object> scanResults) {
    return new AuditEntry(
        "handbook", source.documentId(), "h", Decision.ACCEPTED, null, scanResults, 1, 0);
  }
}

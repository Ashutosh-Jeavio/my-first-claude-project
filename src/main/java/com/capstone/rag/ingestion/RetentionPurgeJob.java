package com.capstone.rag.ingestion;

import com.capstone.rag.config.IngestionProperties;
import java.sql.Timestamp;
import java.time.Instant;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Deletes audit and quarantine rows past the retention period (DATA-03). */
@Component
@Profile("!tools")
class RetentionPurgeJob {

  private final JdbcTemplate jdbcTemplate;
  private final IngestionProperties properties;

  RetentionPurgeJob(JdbcTemplate jdbcTemplate, IngestionProperties properties) {
    this.jdbcTemplate = jdbcTemplate;
    this.properties = properties;
  }

  @Scheduled(cron = "${rag.ingestion.retention.cron}")
  @Transactional
  public void purge() {
    Timestamp cutoff = Timestamp.from(Instant.now().minus(properties.retention().period()));
    jdbcTemplate.update("delete from ingestion_audit_records where created_at < ?", cutoff);
    jdbcTemplate.update("delete from quarantined_items where created_at < ?", cutoff);
    jdbcTemplate.update("delete from retrieval_audit_records where created_at < ?", cutoff);
  }
}

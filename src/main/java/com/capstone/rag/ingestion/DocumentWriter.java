package com.capstone.rag.ingestion;

import com.capstone.rag.vectorstore.ChunkStore;
import java.util.Set;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Replaces everything stored about a document in one transaction. */
@Component
class DocumentWriter {

  private final ChunkStore store;
  private final QuarantineRecords quarantine;

  private final JdbcTemplate jdbcTemplate;
  private final SourceRecords sources;

  DocumentWriter(
      ChunkStore store,
      QuarantineRecords quarantine,
      SourceRecords sources,
      JdbcTemplate jdbcTemplate) {
    this.jdbcTemplate = jdbcTemplate;
    this.sources = sources;
    this.store = store;
    this.quarantine = quarantine;
  }

  @Transactional
  public void replaceDocument(SourceDocument source, Replacement replacement) {
    lock(source.documentId());
    store.deleteByDocument(source.documentId());
    store.save(replacement.chunks());
    sources.upsert(replacement.record());
    quarantine.replaceWithChunks(source, replacement.quarantined());
  }

  /** A quarantined document keeps no searchable chunks, old ones included. */
  @Transactional
  public void quarantineDocument(SourceDocument source, Set<String> ruleIds) {
    lock(source.documentId());
    store.deleteByDocument(source.documentId());
    sources.delete(source.documentId());
    quarantine.replaceWithDocument(source, ruleIds);
  }

  // Held to the end of the transaction, so two writers of one document can't interleave.
  private void lock(String documentId) {
    jdbcTemplate.query(
        "select pg_advisory_xact_lock(hashtextextended(?, 0))", row -> {}, documentId);
  }
}

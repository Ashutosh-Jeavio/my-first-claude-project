package com.capstone.rag.ingestion;

import com.capstone.rag.chunking.QuarantinedChunk;
import com.capstone.rag.embedding.EmbeddedChunk;
import com.capstone.rag.vectorstore.ChunkStore;
import java.util.List;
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

  DocumentWriter(ChunkStore store, QuarantineRecords quarantine, JdbcTemplate jdbcTemplate) {
    this.jdbcTemplate = jdbcTemplate;
    this.store = store;
    this.quarantine = quarantine;
  }

  @Transactional
  public void replaceDocument(
      SourceDocument source, List<EmbeddedChunk> chunks, List<QuarantinedChunk> quarantined) {
    lock(source.documentId());
    store.deleteByDocument(source.documentId());
    store.save(chunks);
    quarantine.replaceWithChunks(source, quarantined);
  }

  /** A quarantined document keeps no searchable chunks, old ones included. */
  @Transactional
  public void quarantineDocument(SourceDocument source, Set<String> ruleIds) {
    lock(source.documentId());
    store.deleteByDocument(source.documentId());
    quarantine.replaceWithDocument(source, ruleIds);
  }

  // Held to the end of the transaction, so two writers of one document can't interleave.
  private void lock(String documentId) {
    jdbcTemplate.query(
        "select pg_advisory_xact_lock(hashtextextended(?, 0))", row -> {}, documentId);
  }
}

package com.capstone.rag.ingestion;

import com.capstone.rag.chunking.Chunk;
import com.capstone.rag.chunking.QuarantinedChunk;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/** Keeps a document's quarantine rows: pointers to the source, never its text (RAG-13). */
@Component
class QuarantineRecords {

  private static final String INSERT =
      "insert into quarantined_items (id, document_id, connector_id, source_path, document_hash,"
          + " scope, chunk_index, char_start, char_end, rule_ids)"
          + " values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";

  private final JdbcTemplate jdbcTemplate;

  QuarantineRecords(JdbcTemplate jdbcTemplate) {
    this.jdbcTemplate = jdbcTemplate;
  }

  void replaceWithDocument(SourceDocument source, Set<String> ruleIds) {
    delete(source.documentId());
    insert(source, null, ruleIds);
  }

  void replaceWithChunks(SourceDocument source, List<QuarantinedChunk> chunks) {
    delete(source.documentId());
    chunks.forEach(quarantined -> insert(source, quarantined.chunk(), quarantined.ruleIds()));
  }

  private void delete(String documentId) {
    jdbcTemplate.update("delete from quarantined_items where document_id = ?", documentId);
  }

  // A null chunk means the whole document is quarantined.
  private void insert(SourceDocument source, Chunk chunk, Set<String> ruleIds) {
    jdbcTemplate.update(connection -> {
      PreparedStatement statement = connection.prepareStatement(INSERT);
      bind(statement, source, chunk);
      statement.setArray(10, connection.createArrayOf("text", ruleIds.stream().sorted().toArray()));
      return statement;
    });
  }

  private static void bind(PreparedStatement statement, SourceDocument source, Chunk chunk)
      throws SQLException {
    statement.setObject(1, UUID.randomUUID());
    statement.setString(2, source.documentId());
    statement.setString(3, source.connectorId());
    statement.setString(4, source.sourcePath());
    statement.setString(5, source.documentHash());
    statement.setString(6, chunk == null ? "document" : "chunk");
    statement.setObject(7, chunk == null ? null : chunk.ordinal());
    statement.setObject(8, chunk == null ? null : chunk.startOffset());
    statement.setObject(9, chunk == null ? null : chunk.endOffset());
  }
}

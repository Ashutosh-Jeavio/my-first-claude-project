package com.capstone.rag.ingestion;

import java.sql.PreparedStatement;
import java.sql.Types;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/** Writes {@code source_documents}. */
@Component
class SourceRecords {

  private static final String UPSERT =
      "insert into source_documents (id, document_id, connector_id, display_name, content_type,"
          + " page_starts, document_hash) values (?, ?, ?, ?, ?, ?, ?)"
          + " on conflict (document_id) do update set connector_id = excluded.connector_id,"
          + " display_name = excluded.display_name, content_type = excluded.content_type,"
          + " page_starts = excluded.page_starts, document_hash = excluded.document_hash,"
          + " updated_at = now()";

  private final JdbcTemplate jdbcTemplate;

  SourceRecords(JdbcTemplate jdbcTemplate) {
    this.jdbcTemplate = jdbcTemplate;
  }

  void upsert(SourceRecord record) {
    jdbcTemplate.update(connection -> {
      PreparedStatement statement = connection.prepareStatement(UPSERT);
      statement.setObject(1, UUID.randomUUID());
      statement.setString(2, record.documentId());
      statement.setString(3, record.connectorId());
      statement.setString(4, record.displayName());
      statement.setString(5, record.contentType());
      if (record.pageStarts().isEmpty()) {
        statement.setNull(6, Types.ARRAY);
      } else {
        statement.setArray(6, connection.createArrayOf("integer", record.pageStarts().toArray()));
      }
      statement.setString(7, record.documentHash());
      return statement;
    });
  }

  void delete(String documentId) {
    jdbcTemplate.update("delete from source_documents where document_id = ?", documentId);
  }
}

package com.capstone.rag.retrieval;

import java.sql.Array;
import java.sql.PreparedStatement;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowCallbackHandler;
import org.springframework.stereotype.Component;

/** Reads, in one query, each document's source record and whether it is quarantined. */
@Component
class SourceChecks {

  private static final String SELECT =
      "select s.document_id, s.display_name, s.page_starts,"
          + " exists(select 1 from quarantined_items q"
          + " where q.document_id = s.document_id and q.scope = 'document') as quarantined"
          + " from source_documents s where s.document_id = any(?)";

  record Row(String displayName, List<Integer> pageStarts, boolean quarantined) {}

  private final JdbcTemplate jdbcTemplate;

  SourceChecks(JdbcTemplate jdbcTemplate) {
    this.jdbcTemplate = jdbcTemplate;
  }

  /** The rows that exist, by document ID. */
  Map<String, Row> load(Collection<String> documentIds) {
    Map<String, Row> rows = new HashMap<>();
    RowCallbackHandler collect =
        result -> {
          Array starts = result.getArray("page_starts");
          rows.put(
              result.getString("document_id"),
              new Row(
                  result.getString("display_name"),
                  starts == null ? List.of() : Arrays.asList((Integer[]) starts.getArray()),
                  result.getBoolean("quarantined")));
        };
    jdbcTemplate.query(
        connection -> {
          PreparedStatement statement = connection.prepareStatement(SELECT);
          statement.setArray(1, connection.createArrayOf("text", documentIds.toArray()));
          return statement;
        },
        collect);
    return rows;
  }
}

package com.capstone.rag.tools;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import org.springframework.boot.ApplicationArguments;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/** Returns the stored chunks of one document, in order. Read-only. */
@Component
public class InspectChunksTool implements DeveloperTool {

  private static final Pattern DOCUMENT_ID = Pattern.compile("^[0-9a-f]{64}$");
  private static final int DEFAULT_LIMIT = 100;
  private static final int MAX_LIMIT = 500;

  private final JdbcTemplate jdbcTemplate;
  private final ObjectMapper objectMapper;

  public InspectChunksTool(JdbcTemplate jdbcTemplate, ObjectMapper objectMapper) {
    this.jdbcTemplate = jdbcTemplate;
    this.objectMapper = objectMapper;
  }

  @Override
  public String name() {
    return "inspect_chunks";
  }

  @Override
  public ToolResult run(ApplicationArguments arguments) {
    String documentId = option(arguments, "document-id", "");
    if (!DOCUMENT_ID.matcher(documentId).matches()) {
      return invalid("--document-id must be 64 lowercase hex characters");
    }
    int limit = parse(option(arguments, "limit", String.valueOf(DEFAULT_LIMIT)));
    if (limit < 1 || limit > MAX_LIMIT) {
      return invalid("--limit must be a whole number from 1 to " + MAX_LIMIT);
    }
    try {
      return chunks(documentId, limit);
    } catch (DataAccessException failure) {
      return ToolResult.error(
          ToolResult.FAILURE, "DATABASE_UNAVAILABLE", ErrorText.reason(failure));
    }
  }

  private ToolResult chunks(String documentId, int limit) {
    Long total =
        jdbcTemplate.queryForObject(
            "select count(*) from document_chunks where metadata->>'document_id' = ?",
            Long.class,
            documentId);
    List<Map<String, Object>> chunks =
        jdbcTemplate.query(
            "select id, content, metadata from document_chunks"
                + " where metadata->>'document_id' = ?"
                + " order by (metadata->>'chunk_index')::int limit ?",
            (row, number) ->
                chunk(
                    row.getString("id"),
                    row.getString("content"),
                    metadata(row.getString("metadata"))),
            documentId,
            limit);
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("documentId", documentId);
    body.put("totalChunks", total);
    body.put("returned", chunks.size());
    body.put("chunks", chunks);
    return new ToolResult(ToolResult.SUCCESS, body);
  }

  private static Map<String, Object> chunk(
      String id, String content, Map<String, Object> metadata) {
    Map<String, Object> chunk = new LinkedHashMap<>();
    chunk.put("id", id);
    chunk.put("chunkIndex", metadata.get("chunk_index"));
    chunk.put("charStart", metadata.get("char_start"));
    chunk.put("charEnd", metadata.get("char_end"));
    chunk.put("content", content);
    chunk.put("metadata", metadata);
    return chunk;
  }

  private Map<String, Object> metadata(String json) {
    try {
      return objectMapper.readValue(json, new TypeReference<Map<String, Object>>() {});
    } catch (JsonProcessingException failure) {
      throw new IllegalStateException("A chunk's metadata is not readable JSON");
    }
  }

  private static String option(ApplicationArguments arguments, String name, String fallback) {
    List<String> values = arguments.getOptionValues(name);
    if (values == null) {
      return fallback;
    }
    return values.isEmpty() ? "" : values.get(0);
  }

  private static int parse(String value) {
    try {
      return Integer.parseInt(value);
    } catch (NumberFormatException notANumber) {
      return 0;
    }
  }

  private static ToolResult invalid(String message) {
    return ToolResult.error(ToolResult.INVALID_INPUT, "VALIDATION_ERROR", message);
  }
}

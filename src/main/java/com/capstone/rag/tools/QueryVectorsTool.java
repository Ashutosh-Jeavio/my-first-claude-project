package com.capstone.rag.tools;

import com.capstone.rag.chunking.PageNumbers;
import com.capstone.rag.config.RagProperties;
import com.capstone.rag.config.RetrievalProperties;
import com.capstone.rag.embedding.VoyageEmbeddingException;
import java.nio.charset.StandardCharsets;
import java.sql.Array;
import java.sql.PreparedStatement;
import java.util.Arrays;
import java.util.Base64;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.tokenizer.JTokkitTokenCountEstimator;
import org.springframework.ai.tokenizer.TokenCountEstimator;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.pgvector.PgVectorStore;
import org.springframework.boot.ApplicationArguments;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowCallbackHandler;
import org.springframework.stereotype.Component;

/** Embeds a query and returns the nearest chunks in {@code document_chunks}. */
@Component
public class QueryVectorsTool implements DeveloperTool {

  private static final int MAX_QUERY_TOKENS = 256;
  private static final int DEFAULT_TOP_K = 5;
  private static final int MAX_TOP_K = 20;
  private static final int CONTENT_PREVIEW_CHARS = 500;

  private final JdbcTemplate jdbcTemplate;
  private final EmbeddingModel embeddingModel;
  private final RagProperties properties;
  private final double threshold;
  private final TokenCountEstimator tokenCounter = new JTokkitTokenCountEstimator();

  public QueryVectorsTool(
      JdbcTemplate jdbcTemplate,
      EmbeddingModel embeddingModel,
      RagProperties properties,
      RetrievalProperties retrieval) {
    this.jdbcTemplate = jdbcTemplate;
    this.embeddingModel = embeddingModel;
    this.properties = properties;
    this.threshold = retrieval.similarityThreshold();
  }

  @Override
  public String name() {
    return "query_vectors";
  }

  @Override
  public ToolResult run(ApplicationArguments arguments) {
    String query = queryText(arguments);
    if (query.isBlank()) {
      return invalid("--query must not be empty");
    }
    if (tokenCounter.estimate(query) > MAX_QUERY_TOKENS) {
      return invalid("--query must be at most " + MAX_QUERY_TOKENS + " tokens");
    }
    int topK = parseTopK(option(arguments, "top-k", String.valueOf(DEFAULT_TOP_K)));
    if (topK < 1 || topK > MAX_TOP_K) {
      return invalid("--top-k must be a whole number from 1 to " + MAX_TOP_K);
    }
    return search(query, topK);
  }

  /**
   * The scripts send the text as {@code --query-base64}: on Windows the Java launcher turns
   * characters outside the ANSI code page into question marks.
   */
  private static String queryText(ApplicationArguments arguments) {
    String encoded = option(arguments, "query-base64", null);
    if (encoded == null) {
      return option(arguments, "query", "");
    }
    try {
      return new String(Base64.getDecoder().decode(encoded), StandardCharsets.UTF_8);
    } catch (IllegalArgumentException notBase64) {
      return "";
    }
  }

  private ToolResult search(String query, int topK) {
    try {
      List<Document> documents =
          queryStore().similaritySearch(SearchRequest.builder().query(query).topK(topK).build());
      Map<String, Object> body = new LinkedHashMap<>();
      body.put("query", query);
      body.put("topK", topK);
      body.put("similarityThreshold", threshold);
      Map<String, Source> sources = sources(documents);
      body.put("results", documents.stream().map(document -> toResult(document, sources)).toList());
      return new ToolResult(ToolResult.SUCCESS, body);
    } catch (VoyageEmbeddingException failure) {
      return ToolResult.error(
          ToolResult.FAILURE, "EMBEDDING_FAILED", ErrorText.redact(failure.getMessage()));
    } catch (DataAccessException failure) {
      return ToolResult.error(
          ToolResult.FAILURE, "DATABASE_UNAVAILABLE", ErrorText.reason(failure));
    }
  }

  private PgVectorStore queryStore() {
    return PgVectorStore.builder(jdbcTemplate, new QueryInputEmbeddingModel(embeddingModel))
        .vectorTableName("document_chunks")
        .dimensions(properties.embedding().dimensions())
        .initializeSchema(false)
        .vectorTableValidationsEnabled(false)
        .build();
  }

  /** The option's first value; the fallback when it is absent, empty when it has no value. */
  private static String option(ApplicationArguments arguments, String name, String fallback) {
    List<String> values = arguments.getOptionValues(name);
    if (values == null) {
      return fallback;
    }
    return values.isEmpty() ? "" : values.get(0);
  }

  private static int parseTopK(String value) {
    try {
      return Integer.parseInt(value);
    } catch (NumberFormatException notANumber) {
      return 0;
    }
  }

  private static ToolResult invalid(String message) {
    return ToolResult.error(ToolResult.INVALID_INPUT, "VALIDATION_ERROR", message);
  }

  private record Source(String displayName, List<Integer> pageStarts) {}

  // One read for all the results; a chunk stored without a source record has no name or page.
  private Map<String, Source> sources(List<Document> documents) {
    Object[] ids =
        documents.stream()
            .map(document -> document.getMetadata().get("document_id"))
            .filter(String.class::isInstance)
            .distinct()
            .toArray();
    Map<String, Source> sources = new HashMap<>();
    if (ids.length == 0) {
      return sources;
    }
    RowCallbackHandler collect =
        row -> {
          Array starts = row.getArray("page_starts");
          sources.put(
              row.getString("document_id"),
              new Source(
                  row.getString("display_name"),
                  starts == null ? List.of() : Arrays.asList((Integer[]) starts.getArray())));
        };
    jdbcTemplate.query(
        connection -> {
          PreparedStatement statement =
              connection.prepareStatement(
                  "select document_id, display_name, page_starts from source_documents"
                      + " where document_id = any(?)");
          statement.setArray(1, connection.createArrayOf("text", ids));
          return statement;
        },
        collect);
    return sources;
  }

  private Map<String, Object> toResult(Document document, Map<String, Source> sources) {
    Source source = sources.get(String.valueOf(document.getMetadata().get("document_id")));
    Integer page =
        source != null && document.getMetadata().get("char_start") instanceof Number start
            ? PageNumbers.pageAt(source.pageStarts(), start.intValue())
            : null;
    Map<String, Object> result = new LinkedHashMap<>();
    result.put("id", document.getId());
    result.put("score", document.getScore());
    result.put("passesThreshold", document.getScore() >= threshold);
    result.put("documentName", source == null ? null : source.displayName());
    result.put("page", page);
    result.put("content", preview(document.getText()));
    result.put("metadata", document.getMetadata());
    return result;
  }

  private static String preview(String content) {
    if (content.length() <= CONTENT_PREVIEW_CHARS) {
      return content;
    }
    int end =
        Character.isHighSurrogate(content.charAt(CONTENT_PREVIEW_CHARS - 1))
            ? CONTENT_PREVIEW_CHARS - 1
            : CONTENT_PREVIEW_CHARS;
    return content.substring(0, end);
  }
}

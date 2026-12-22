package com.capstone.rag.tools;

import com.capstone.rag.config.RagProperties;
import com.capstone.rag.embedding.VoyageEmbeddingException;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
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
  private final TokenCountEstimator tokenCounter = new JTokkitTokenCountEstimator();

  public QueryVectorsTool(
      JdbcTemplate jdbcTemplate, EmbeddingModel embeddingModel, RagProperties properties) {
    this.jdbcTemplate = jdbcTemplate;
    this.embeddingModel = embeddingModel;
    this.properties = properties;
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
      body.put("results", documents.stream().map(QueryVectorsTool::toResult).toList());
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

  private static Map<String, Object> toResult(Document document) {
    Map<String, Object> result = new LinkedHashMap<>();
    result.put("id", document.getId());
    result.put("score", document.getScore());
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

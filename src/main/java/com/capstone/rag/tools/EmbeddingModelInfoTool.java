package com.capstone.rag.tools;

import com.capstone.rag.config.RagProperties;
import com.capstone.rag.embedding.VoyageProperties;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.boot.ApplicationArguments;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/** Returns the configured embedding model and the vector table's dimension. */
@Component
public class EmbeddingModelInfoTool implements DeveloperTool {

  private final JdbcTemplate jdbcTemplate;
  private final RagProperties properties;
  private final VoyageProperties voyage;

  public EmbeddingModelInfoTool(
      JdbcTemplate jdbcTemplate, RagProperties properties, VoyageProperties voyage) {
    this.jdbcTemplate = jdbcTemplate;
    this.properties = properties;
    this.voyage = voyage;
  }

  @Override
  public String name() {
    return "get_embedding_model_info";
  }

  @Override
  public ToolResult run(ApplicationArguments arguments) {
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("provider", properties.embedding().provider());
    body.put("model", properties.embedding().model());
    body.put("dimensions", properties.embedding().dimensions());
    body.put("tableDimensions", null);
    body.put("apiKeyConfigured", !voyage.apiKey().isBlank());
    try {
      body.put("tableDimensions", tableDimensions());
      return new ToolResult(ToolResult.SUCCESS, body);
    } catch (DataAccessException failure) {
      body.put("error", ErrorText.reason(failure));
      return new ToolResult(ToolResult.FAILURE, body);
    }
  }

  private Integer tableDimensions() {
    List<Integer> declared =
        jdbcTemplate.queryForList(
            "select atttypmod from pg_attribute"
                + " where attrelid = to_regclass('document_chunks') and attname = 'embedding'",
            Integer.class);
    return declared.isEmpty() ? null : declared.get(0);
  }
}

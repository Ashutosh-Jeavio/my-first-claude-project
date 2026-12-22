package com.capstone.rag.tools;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.boot.ApplicationArguments;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/** Reports whether PostgreSQL and pgvector are reachable, with stats for each table. */
@Component
public class CheckPgvectorTool implements DeveloperTool {

  private final JdbcTemplate jdbcTemplate;

  public CheckPgvectorTool(JdbcTemplate jdbcTemplate) {
    this.jdbcTemplate = jdbcTemplate;
  }

  @Override
  public String name() {
    return "check_pgvector";
  }

  @Override
  public ToolResult run(ApplicationArguments arguments) {
    try {
      return report();
    } catch (DataAccessException failure) {
      return down(ErrorText.reason(failure));
    }
  }

  private ToolResult report() {
    String postgresVersion = jdbcTemplate.queryForObject("select version()", String.class);
    List<String> extension =
        jdbcTemplate.queryForList(
            "select extversion from pg_extension where extname = 'vector'", String.class);
    if (extension.isEmpty()) {
      return down("pgvector extension not installed");
    }
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("status", "UP");
    body.put("postgresVersion", postgresVersion);
    body.put("pgvectorVersion", extension.get(0));
    body.put("tables", tables());
    return new ToolResult(ToolResult.SUCCESS, body);
  }

  private List<Map<String, Object>> tables() {
    return jdbcTemplate
        .queryForList(
            "select table_name from information_schema.tables"
                + " where table_schema = 'public' and table_type = 'BASE TABLE'"
                + " order by table_name",
            String.class)
        .stream()
        .map(this::stats)
        .toList();
  }

  private Map<String, Object> stats(String table) {
    String qualified = "public." + quoteIdentifier(table);
    Map<String, Object> stats = new LinkedHashMap<>();
    stats.put("name", table);
    // The name comes from the catalog and is quoted: an identifier cannot be a bound parameter.
    stats.put(
        "rowCount", jdbcTemplate.queryForObject("select count(*) from " + qualified, Long.class));
    stats.put(
        "totalSize",
        jdbcTemplate.queryForObject(
            "select pg_size_pretty(pg_total_relation_size(to_regclass(?)))",
            String.class,
            qualified));
    stats.put(
        "indexes",
        jdbcTemplate.queryForList(
            "select indexname from pg_indexes where schemaname = 'public' and tablename = ?"
                + " order by indexname",
            String.class,
            table));
    return stats;
  }

  private static String quoteIdentifier(String identifier) {
    return '"' + identifier.replace("\"", "\"\"") + '"';
  }

  private static ToolResult down(String error) {
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("status", "DOWN");
    body.put("error", error);
    return new ToolResult(ToolResult.FAILURE, body);
  }
}

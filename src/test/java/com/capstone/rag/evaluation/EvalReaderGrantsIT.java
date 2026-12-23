package com.capstone.rag.evaluation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.capstone.rag.support.IntegrationTest;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.containers.PostgreSQLContainer;

@IntegrationTest
class EvalReaderGrantsIT {

  private static final String PASSWORD = "test-reader-password";

  @Autowired private JdbcTemplate jdbc;
  @Autowired private PostgreSQLContainer<?> postgres;

  @BeforeEach
  void grant() throws IOException {
    if (jdbc.queryForList("select 1 from pg_roles where rolname = 'rag_eval_reader'").isEmpty()) {
      jdbc.execute("CREATE ROLE rag_eval_reader LOGIN PASSWORD '" + PASSWORD + "'");
    }
    String sql =
        Files.readAllLines(Path.of("eval/sidecar/reader_grants.sql")).stream()
            .filter(line -> !line.startsWith("--"))
            .collect(Collectors.joining("\n"));
    Stream.of(sql.split(";")).map(String::strip).filter(s -> !s.isEmpty()).forEach(jdbc::execute);
  }

  @Test
  void readsTheTwoColumnsOfEachTable() throws SQLException {
    run("select request_id, injected from retrieval_audit_records");
    run("select id, content from document_chunks");
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "select query_hash from retrieval_audit_records",
        "select embedding from document_chunks",
        "select metadata from document_chunks",
        "select * from source_documents",
        "select * from ingestion_audit_records",
        "insert into document_chunks (id) values (gen_random_uuid())",
        "update document_chunks set content = 'x'",
        "delete from retrieval_audit_records"
      })
  void isRefusedEverythingElse(String sql) {
    assertThatThrownBy(() -> run(sql))
        .isInstanceOfSatisfying(
            SQLException.class, e -> assertThat(e.getSQLState()).isEqualTo("42501"));
  }

  private void run(String sql) throws SQLException {
    try (Connection connection =
            DriverManager.getConnection(postgres.getJdbcUrl(), "rag_eval_reader", PASSWORD);
        Statement statement = connection.createStatement()) {
      statement.execute(sql);
    }
  }
}

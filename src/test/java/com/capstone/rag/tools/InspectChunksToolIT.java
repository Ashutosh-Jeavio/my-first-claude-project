package com.capstone.rag.tools;

import static org.assertj.core.api.Assertions.assertThat;

import com.capstone.rag.support.IntegrationTest;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

@IntegrationTest
class InspectChunksToolIT {

  private static final String ID = "a".repeat(64);

  @Autowired private InspectChunksTool tool;
  @Autowired private JdbcTemplate jdbc;

  @AfterEach
  void clean() {
    jdbc.update("delete from document_chunks");
  }

  @Test
  void returnsChunksInOrderWithTextAndMetadata() {
    insert(1, "second");
    insert(0, "first");
    Map<String, Object> body = run("--document-id=" + ID).body();
    assertThat(body).containsEntry("totalChunks", 2L).containsEntry("returned", 2);
    assertThat((List<?>) body.get("chunks"))
        .extracting("content")
        .containsExactly("first", "second");
    assertThat((List<?>) body.get("chunks")).extracting("chunkIndex").containsExactly(0, 1);
    assertThat(run("--document-id=" + ID, "--limit=1").body())
        .containsEntry("totalChunks", 2L)
        .containsEntry("returned", 1);
  }

  @Test
  void anUnknownIdIsEmpty() {
    assertThat(run("--document-id=" + "b".repeat(64)).body()).containsEntry("totalChunks", 0L);
  }

  static Stream<List<String>> badArguments() {
    return Stream.of(
        List.of(),
        List.of("--document-id=abc"),
        List.of("--document-id=" + ID, "--limit=0"),
        List.of("--document-id=" + ID, "--limit=501"),
        List.of("--document-id=" + ID, "--limit=x"));
  }

  @ParameterizedTest
  @MethodSource("badArguments")
  void badInputExitsWith2(List<String> args) {
    assertThat(run(args.toArray(String[]::new)).exitCode()).isEqualTo(2);
  }

  @Test
  void aDownDatabaseExitsWith1() {
    InspectChunksTool down =
        new InspectChunksTool(
            new JdbcTemplate(new DriverManagerDataSource("jdbc:postgresql://localhost:1/none")),
            new ObjectMapper());
    ToolResult result = down.run(new DefaultApplicationArguments("--document-id=" + ID));
    assertThat(result.exitCode()).isEqualTo(1);
    assertThat(result.body().toString()).contains("DATABASE_UNAVAILABLE");
  }

  private ToolResult run(String... args) {
    return tool.run(new DefaultApplicationArguments(args));
  }

  private void insert(int index, String content) {
    String metadata =
        "{\"document_id\": \"%s\", \"chunk_index\": %d, \"char_start\": 0, \"char_end\": 5}"
            .formatted(ID, index);
    jdbc.update(
        "insert into document_chunks (id, content, metadata, embedding)"
            + " values (gen_random_uuid(), ?, ?::jsonb, array_fill(1, array[1024])::vector)",
        content,
        metadata);
  }
}

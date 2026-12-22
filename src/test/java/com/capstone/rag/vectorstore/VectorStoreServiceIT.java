package com.capstone.rag.vectorstore;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.capstone.rag.chunking.Chunk;
import com.capstone.rag.embedding.EmbeddedChunk;
import com.capstone.rag.support.IntegrationTest;
import java.sql.Statement;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;

@IntegrationTest
class VectorStoreServiceIT {

  @Autowired private VectorStoreService store;
  @Autowired private JdbcTemplate jdbc;

  @AfterEach
  void clean() {
    jdbc.update("delete from document_chunks");
  }

  @Test
  void savesContentAndOnlyTheAllowedMetadata() {
    store.save(List.of(chunk("doc-a", 0, metadata("doc-a", 0))));
    assertThat(
            jdbc.queryForList(
                "select jsonb_object_keys(metadata) from document_chunks", String.class))
        .containsExactlyInAnyOrder(
            "document_id",
            "chunk_index",
            "char_start",
            "char_end",
            "tenant_id",
            "sensitivity_label",
            "allowed_roles");
    assertThat(jdbc.queryForObject("select content from document_chunks", String.class))
        .isEqualTo("text 0");
  }

  @ParameterizedTest
  @ValueSource(strings = {"tenant_id", "sensitivity_label", "allowed_roles"})
  void aMissingAccessFieldSavesNothing(String key) {
    Map<String, Object> broken = metadata("doc-a", 1);
    broken.remove(key);
    assertThatThrownBy(() ->
            store.save(List.of(chunk("doc-a", 0, metadata("doc-a", 0)), chunk("doc-a", 1, broken))))
        .isInstanceOf(MissingMetadataException.class);
    assertThat(count()).isZero();
  }

  @Test
  void deleteByDocumentRemovesAllOfOneDocument() {
    store.save(
        List.of(chunk("doc-a", 0, metadata("doc-a", 0)), chunk("doc-b", 0, metadata("doc-b", 0))));
    store.deleteByDocument("doc-a");
    assertThat(count()).isEqualTo(1);
  }

  @Test
  void aRoleWithoutGrantsReadsNothing() {
    jdbc.execute(
        (ConnectionCallback<Void>)
            connection -> {
              try (Statement statement = connection.createStatement()) {
                statement.execute("create role test_no_grants");
                statement.execute("set role test_no_grants");
                try {
                  for (String table :
                      List.of("document_chunks", "ingestion_audit_records", "quarantined_items")) {
                    assertThatThrownBy(
                            () -> statement.executeQuery("select count(*) from " + table))
                        .hasMessageContaining("permission denied");
                  }
                } finally {
                  statement.execute("reset role");
                  statement.execute("drop role test_no_grants");
                }
              }
              return null;
            });
  }

  private int count() {
    return jdbc.queryForObject("select count(*) from document_chunks", Integer.class);
  }

  private static Map<String, Object> metadata(String documentId, int index) {
    return new HashMap<>(
        Map.of(
            "document_id",
            documentId,
            "chunk_index",
            index,
            "char_start",
            0,
            "char_end",
            5,
            "tenant_id",
            "test-tenant",
            "sensitivity_label",
            "internal",
            "allowed_roles",
            List.of("employee")));
  }

  private static EmbeddedChunk chunk(String documentId, int index, Map<String, Object> metadata) {
    float[] vector = new float[1024];
    Arrays.fill(vector, 1f);
    Chunk chunk =
        new Chunk(UUID.randomUUID().toString(), documentId, index, 0, 5, "text " + index, metadata);
    return new EmbeddedChunk(chunk, vector);
  }
}

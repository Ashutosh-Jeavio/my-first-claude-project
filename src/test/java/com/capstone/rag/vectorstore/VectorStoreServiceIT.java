package com.capstone.rag.vectorstore;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.capstone.rag.chunking.Chunk;
import com.capstone.rag.config.SensitivityLabel;
import com.capstone.rag.embedding.EmbeddedChunk;
import com.capstone.rag.support.IntegrationTest;
import java.sql.Statement;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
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
                      List.of(
                          "document_chunks",
                          "ingestion_audit_records",
                          "quarantined_items",
                          "source_documents",
                          "retrieval_audit_records")) {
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

  // The query vector is (1, 0, ...); a chunk at (a, b, ...) has similarity a / sqrt(a^2 + b^2),
  // so (3, 4) is exactly 0.6.
  @Test
  void onlyChunksAtOrAboveTheThresholdComeBackHighestFirst() {
    store.save(List.of(similar("low", 3, 4), similar("high", 19, 6), similar("mid", 4, 3)));
    assertThat(search(5, 0.75))
        .extracting(found -> found.chunk().documentId())
        .containsExactly("high", "mid");
    assertThat(search(5, 0.75).get(0).score()).isGreaterThan(search(5, 0.75).get(1).score());
  }

  @Test
  void topKLimitsTheResults() {
    store.save(List.of(similar("mid", 4, 3), similar("high", 19, 6)));
    assertThat(search(1, 0.75))
        .extracting(found -> found.chunk().documentId())
        .containsExactly("high");
  }

  @Test
  void aSimilarityEqualToTheThresholdIsKept() {
    store.save(List.of(similar("edge", 3, 4)));
    assertThat(search(5, 0.6)).hasSize(1);
  }

  @Test
  void anotherTenantsChunksNeverComeBack() {
    store.save(List.of(similar("doc-a", 1, 0)));
    assertThat(store.search(query("other-tenant", Set.of("employee"), 5, 0.0))).isEmpty();
  }

  @Test
  void aRoleMustOverlap() {
    store.save(List.of(similar("doc-a", 1, 0)));
    assertThat(store.search(query("test-tenant", Set.of("hr"), 5, 0.0))).isEmpty();
    assertThat(store.search(query("test-tenant", Set.of("hr", "employee"), 5, 0.0))).hasSize(1);
  }

  @Test
  void aLabelOutsideTheAllowedSetIsExcluded() {
    Map<String, Object> restricted = metadata("doc-r", 0);
    restricted.put("sensitivity_label", "restricted");
    store.save(List.of(chunk("doc-r", 0, restricted)));
    assertThat(store.search(query("test-tenant", Set.of("employee"), 5, 0.0))).isEmpty();
  }

  @Test
  void aFilterValueCannotWidenTheSearch() {
    store.save(List.of(similar("doc-a", 1, 0)));
    String tenant = "x\" || $.tenant_id == \"test-tenant";
    assertThat(store.search(query(tenant, Set.of("employee"), 5, 0.0))).isEmpty();
  }

  @Test
  void theChunkIsRebuiltFromItsMetadata() {
    store.save(List.of(chunk("doc-a", 3, metadata("doc-a", 3))));
    Chunk found = store.search(query("test-tenant", Set.of("employee"), 5, 0.0)).get(0).chunk();
    assertThat(found.documentId()).isEqualTo("doc-a");
    assertThat(found.ordinal()).isEqualTo(3);
    assertThat(found.startOffset()).isZero();
    assertThat(found.endOffset()).isEqualTo(5);
    assertThat(found.text()).isEqualTo("text 3");
    assertThat(found.metadata()).containsKey("sensitivity_label").doesNotContainKey("distance");
  }

  private List<StoredChunk> search(int topK, double threshold) {
    return store.search(query("test-tenant", Set.of("employee"), topK, threshold));
  }

  private static RetrievalQuery query(
      String tenant, Set<String> roles, int topK, double threshold) {
    float[] vector = new float[1024];
    vector[0] = 1f;
    return new RetrievalQuery(
        vector, topK, threshold, tenant, SensitivityLabel.INTERNAL.allowedUpTo(), roles);
  }

  private static EmbeddedChunk similar(String documentId, float first, float second) {
    float[] vector = new float[1024];
    vector[0] = first;
    vector[1] = second;
    return new EmbeddedChunk(chunk(documentId, 0, metadata(documentId, 0)).chunk(), vector);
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

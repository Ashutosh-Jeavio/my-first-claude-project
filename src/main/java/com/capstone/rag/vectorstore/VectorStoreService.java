package com.capstone.rag.vectorstore;

import com.capstone.rag.chunking.Chunk;
import com.capstone.rag.config.RagProperties;
import com.capstone.rag.config.SensitivityLabel;
import com.capstone.rag.embedding.EmbeddedChunk;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.pgvector.PgVectorStore;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

/** Writes chunks to {@code document_chunks} through {@code PgVectorStore}. */
@Component
public class VectorStoreService implements ChunkStore {

  private final JdbcTemplate jdbcTemplate;
  private final int dimensions;

  public VectorStoreService(JdbcTemplate jdbcTemplate, RagProperties properties) {
    this.jdbcTemplate = jdbcTemplate;
    this.dimensions = properties.embedding().dimensions();
  }

  @Override
  public void save(List<EmbeddedChunk> chunks) {
    if (chunks.isEmpty()) {
      return;
    }
    // Every chunk is checked before any is written.
    chunks.forEach(embedded -> requireAccessTags(embedded.chunk()));
    store(chunks).add(chunks.stream().map(VectorStoreService::toDocument).toList());
  }

  @Override
  public void deleteByDocument(String documentId) {
    jdbcTemplate.update(
        "delete from document_chunks where metadata->>'document_id' = ?", documentId);
  }

  private PgVectorStore store(List<EmbeddedChunk> chunks) {
    Map<String, float[]> vectors =
        chunks.stream().collect(Collectors.toMap(e -> e.chunk().chunkId(), EmbeddedChunk::vector));
    return PgVectorStore.builder(jdbcTemplate, new PrecomputedEmbeddingModel(vectors, dimensions))
        .vectorTableName("document_chunks")
        .dimensions(dimensions)
        .initializeSchema(false)
        .vectorTableValidationsEnabled(false)
        .build();
  }

  private static void requireAccessTags(Chunk chunk) {
    Map<String, Object> metadata = chunk.metadata();
    require(isText(metadata.get("tenant_id")), "tenant_id");
    require(
        metadata.get("sensitivity_label") instanceof String label
            && SensitivityLabel.fromValue(label).isPresent(),
        "sensitivity_label");
    require(
        metadata.get("allowed_roles") instanceof Collection<?> roles
            && !roles.isEmpty()
            && roles.stream().allMatch(VectorStoreService::isText),
        "allowed_roles");
  }

  private static boolean isText(Object value) {
    return value instanceof String text && StringUtils.hasText(text);
  }

  private static void require(boolean present, String field) {
    if (!present) {
      throw new MissingMetadataException("A chunk is missing " + field);
    }
  }

  private static Document toDocument(EmbeddedChunk embedded) {
    Chunk chunk = embedded.chunk();
    return Document.builder()
        .id(chunk.chunkId())
        .text(chunk.text())
        .metadata(chunk.metadata())
        .build();
  }
}

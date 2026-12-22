package com.capstone.rag.vectorstore;

import com.capstone.rag.chunking.Chunk;
import com.capstone.rag.config.RagProperties;
import com.capstone.rag.config.SensitivityLabel;
import com.capstone.rag.embedding.EmbeddedChunk;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.filter.FilterExpressionBuilder;
import org.springframework.ai.vectorstore.pgvector.PgVectorStore;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

/** Writes and searches {@code document_chunks} through {@code PgVectorStore}. */
@Component
public class VectorStoreService implements ChunkStore {

  // Far below any real difference between two similarities.
  private static final double THRESHOLD_TOLERANCE = 1e-9;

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

  @Override
  public List<StoredChunk> search(RetrievalQuery query) {
    requireFilters(query);
    FilterExpressionBuilder filter = new FilterExpressionBuilder();
    SearchRequest request =
        SearchRequest.builder()
            .query("precomputed")
            .topK(query.topK())
            // PgVectorStore keeps distance < 1 - threshold, which would drop a similarity equal to
            // the threshold.
            .similarityThreshold(Math.max(0.0, query.similarityThreshold() - THRESHOLD_TOLERANCE))
            .filterExpression(
                filter
                    .and(
                        filter.and(
                            filter.eq("tenant_id", query.tenantId()),
                            filter.in("sensitivity_label", labels(query))),
                        filter.in("allowed_roles", List.<Object>copyOf(query.roles())))
                    .build())
            .build();
    PrecomputedEmbeddingModel model =
        PrecomputedEmbeddingModel.forQuery(query.vector(), dimensions);
    return builder(model).similaritySearch(request).stream()
        .map(VectorStoreService::toStoredChunk)
        .toList();
  }

  private static List<Object> labels(RetrievalQuery query) {
    return query.allowedLabels().stream().sorted().<Object>map(SensitivityLabel::value).toList();
  }

  private static void requireFilters(RetrievalQuery query) {
    if (query.vector() == null
        || !StringUtils.hasText(query.tenantId())
        || query.allowedLabels() == null
        || query.allowedLabels().isEmpty()
        || query.roles() == null
        || query.roles().isEmpty()
        || query.topK() < 1) {
      throw new IllegalArgumentException("A search needs a tenant, labels, roles and a top-k");
    }
  }

  private static StoredChunk toStoredChunk(Document document) {
    Map<String, Object> metadata = new HashMap<>(document.getMetadata());
    metadata.remove("distance");
    Chunk chunk =
        new Chunk(
            document.getId(),
            (String) metadata.get("document_id"),
            number(metadata, "chunk_index"),
            number(metadata, "char_start"),
            number(metadata, "char_end"),
            document.getText(),
            Map.copyOf(metadata));
    return new StoredChunk(chunk, document.getScore() == null ? 0 : document.getScore());
  }

  private static int number(Map<String, Object> metadata, String key) {
    return metadata.get(key) instanceof Number value ? value.intValue() : 0;
  }

  private PgVectorStore store(List<EmbeddedChunk> chunks) {
    Map<String, float[]> vectors =
        chunks.stream().collect(Collectors.toMap(e -> e.chunk().chunkId(), EmbeddedChunk::vector));
    return builder(new PrecomputedEmbeddingModel(vectors, dimensions));
  }

  private PgVectorStore builder(PrecomputedEmbeddingModel model) {
    return PgVectorStore.builder(jdbcTemplate, model)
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

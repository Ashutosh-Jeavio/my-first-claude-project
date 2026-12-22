package com.capstone.rag;

import static org.assertj.core.api.Assertions.assertThat;

import com.capstone.rag.embedding.VoyageEmbeddingModel;
import com.capstone.rag.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.pgvector.PgVectorStore;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;

@IntegrationTest
class ApplicationContextIT {

  @Autowired private ApplicationContext context;
  @Autowired private JdbcTemplate jdbcTemplate;

  @Test
  void contextStartsAgainstTheContainer() {
    assertThat(context).isNotNull();
  }

  @Test
  void flywayAppliedV1() {
    assertThat(
            queryFor(
                Integer.class,
                "select count(*) from flyway_schema_history where version = '1' and success"))
        .isEqualTo(1);
  }

  @Test
  void vectorExtensionIsInstalled() {
    assertThat(
            queryFor(String.class, "select extversion from pg_extension where extname = 'vector'"))
        .isNotNull();
  }

  @Test
  void documentChunksHasTheDesignedColumns() {
    assertThat(
            jdbcTemplate.queryForList(
                "select column_name from information_schema.columns"
                    + " where table_name = 'document_chunks'",
                String.class))
        .containsExactlyInAnyOrder(
            "id", "content", "metadata", "embedding", "created_at", "updated_at");
  }

  @Test
  void embeddingColumnIs1024Dimensions() {
    assertThat(
            queryFor(
                Integer.class,
                "select atttypmod from pg_attribute where attrelid ="
                    + " to_regclass('document_chunks') and attname = 'embedding'"))
        .isEqualTo(1024);
  }

  @Test
  void hnswCosineIndexExists() {
    assertThat(
            queryFor(
                String.class,
                "select indexdef from pg_indexes"
                    + " where indexname = 'idx_document_chunks_embedding'"))
        .contains("hnsw")
        .contains("vector_cosine_ops");
  }

  @Test
  void voyageIsTheOnlyEmbeddingModel() {
    assertThat(context.getBeansOfType(EmbeddingModel.class).values())
        .singleElement()
        .isInstanceOf(VoyageEmbeddingModel.class);
  }

  @Test
  void vectorStoreIsPgVector() {
    assertThat(context.getBean(VectorStore.class)).isInstanceOf(PgVectorStore.class);
  }

  @Test
  void geminiChatModelIsWired() {
    assertThat(context.getBeanProvider(ChatModel.class).getIfAvailable()).isNotNull();
  }

  // Ours replaces the auto-configured client, so the timeout applies.
  @Test
  void thereIsOneGeminiClient() {
    assertThat(context.getBeansOfType(com.google.genai.Client.class)).hasSize(1);
  }

  @Test
  void chatClientCanBeBuiltWithoutTheExcludedMcpLibrary() {
    assertThat(context.getBean(ChatClient.Builder.class).build()).isNotNull();
  }

  private <T> T queryFor(Class<T> type, String sql) {
    return jdbcTemplate.queryForObject(sql, type);
  }
}

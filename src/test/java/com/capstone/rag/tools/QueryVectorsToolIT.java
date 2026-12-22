package com.capstone.rag.tools;

import static org.assertj.core.api.Assertions.assertThat;

import com.capstone.rag.config.RagProperties;
import com.capstone.rag.config.RetrievalProperties;
import com.capstone.rag.embedding.VoyageEmbeddingOptions;
import com.capstone.rag.support.FakeEmbeddingConfig;
import com.capstone.rag.support.FakeEmbeddingConfig.FakeEmbeddingModel;
import com.capstone.rag.support.IntegrationTest;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

@IntegrationTest
@Import(FakeEmbeddingConfig.class)
class QueryVectorsToolIT {

  @Autowired private QueryVectorsTool tool;
  @Autowired private VectorStore vectorStore;
  @Autowired private FakeEmbeddingModel embeddingModel;
  @Autowired private JdbcTemplate jdbcTemplate;
  @Autowired private RagProperties properties;
  @Autowired private RetrievalProperties retrieval;
  @Autowired private ObjectMapper objectMapper;

  @BeforeEach
  void resetTheFake() {
    embeddingModel.reset();
  }

  @AfterEach
  void emptyTheTable() {
    jdbcTemplate.update("delete from document_chunks");
    jdbcTemplate.update("delete from source_documents");
  }

  @Test
  void emptyStoreReturnsEmptyResults() {
    ToolResult result = run("--query=hello");

    assertThat(result.exitCode()).isZero();
    assertThat(result.body()).containsEntry("query", "hello").containsEntry("topK", 5);
    assertThat(results(result)).isEmpty();
  }

  @Test
  void returnsTheNearestChunkFirst() {
    vectorStore.add(
        List.of(
            new Document("alpha chunk", Map.of("source", "a")),
            new Document("beta chunk", Map.of("source", "b"))));

    Map<?, ?> first = (Map<?, ?>) results(run("--query=alpha chunk")).get(0);

    assertThat(first.get("content")).isEqualTo("alpha chunk");
    assertThat((Double) first.get("score")).isGreaterThan(0.99);
    assertThat((String) first.get("id")).isNotBlank();
    assertThat(first.get("metadata")).isNotNull();
    assertThat(results(run("--query=alpha chunk", "--top-k=1"))).hasSize(1);
  }

  @Test
  void embedsTheQueryWithTheQueryInputType() {
    run("--query=hello");

    assertThat(embeddingModel.recordedOptions())
        .singleElement()
        .isInstanceOfSatisfying(
            VoyageEmbeddingOptions.class,
            options ->
                assertThat(options.inputType()).isEqualTo(VoyageEmbeddingOptions.InputType.QUERY));
  }

  @Test
  void contentIsTruncatedTo500Characters() {
    String content = "x".repeat(600);
    vectorStore.add(List.of(new Document(content)));

    // The fake's vectors only rank an identical text reliably, so the query repeats the chunk.
    Map<?, ?> first = (Map<?, ?>) results(run("--query=" + content)).get(0);

    assertThat((String) first.get("content")).hasSize(500);
  }

  @Test
  void truncationNeverSplitsASurrogatePair() {
    String content = "x".repeat(499) + "😀".repeat(5);
    vectorStore.add(List.of(new Document(content)));

    Map<?, ?> first = (Map<?, ?>) results(run("--query=" + content)).get(0);

    assertThat((String) first.get("content")).isEqualTo("x".repeat(499));
  }

  @ParameterizedTest
  @MethodSource("invalidArguments")
  void validationErrorsExitWith2BeforeAnyEmbeddingCall(List<String> arguments) {
    ToolResult result = run(arguments.toArray(String[]::new));

    assertError(result, 2, "VALIDATION_ERROR");
    assertThat(embeddingModel.recordedOptions()).isEmpty();
  }

  static Stream<List<String>> invalidArguments() {
    return Stream.of(
        List.of(),
        List.of("--query"),
        List.of("--query="),
        List.of("--query=   "),
        List.of("--query=" + "token ".repeat(300)),
        List.of("--query=hello", "--top-k=0"),
        List.of("--query=hello", "--top-k=21"),
        List.of("--query=hello", "--top-k=abc"),
        List.of("--query=hello", "--top-k="),
        List.of("--query=hello", "--top-k"));
  }

  @Test
  void unicodeQueryIsAccepted() throws Exception {
    ToolResult result = run("--query=café ☕ 検索");

    assertThat(result.exitCode()).isZero();
    assertThat(
            objectMapper
                .readTree(objectMapper.writeValueAsString(result.body()))
                .path("query")
                .asText())
        .isEqualTo("café ☕ 検索");
  }

  @Test
  void aBase64QueryIsDecodedAsUtf8() {
    String encoded = Base64.getEncoder().encodeToString("café 検索".getBytes(StandardCharsets.UTF_8));

    assertThat(run("--query-base64=" + encoded).body()).containsEntry("query", "café 検索");
  }

  @Test
  void aBrokenBase64QueryIsAValidationError() {
    assertError(run("--query-base64=%%%"), 2, "VALIDATION_ERROR");
    assertThat(embeddingModel.recordedOptions()).isEmpty();
  }

  @Test
  void embeddingFailureExitsWith1() {
    embeddingModel.failNextCalls(true);

    Map<?, ?> error = assertError(run("--query=hello"), 1, "EMBEDDING_FAILED");

    assertThat((String) error.get("message")).isEqualTo("boom");
  }

  @Test
  void databaseFailureExitsWith1() {
    QueryVectorsTool unreachable =
        new QueryVectorsTool(
            new JdbcTemplate(new DriverManagerDataSource("jdbc:postgresql://localhost:1/none")),
            embeddingModel,
            properties,
            retrieval);

    assertError(
        unreachable.run(new DefaultApplicationArguments("--query=hello")),
        1,
        "DATABASE_UNAVAILABLE");
  }

  @ParameterizedTest
  @MethodSource("boundaryArguments")
  void valuesExactlyOnALimitAreAccepted(List<String> arguments) {
    assertThat(run(arguments.toArray(String[]::new)).exitCode()).isZero();
  }

  static Stream<List<String>> boundaryArguments() {
    // "token" followed by 255 " token" is exactly 256 tokens.
    return Stream.of(
        List.of("--query=token" + " token".repeat(255)),
        List.of("--query=hello", "--top-k=1"),
        List.of("--query=hello", "--top-k=20"));
  }

  @Test
  void aQueryOneTokenOverTheLimitIsRejected() {
    assertError(run("--query=token" + " token".repeat(256)), 2, "VALIDATION_ERROR");
  }

  @Test
  void resultsCarryNamePageAndThresholdFlag() {
    jdbcTemplate.update(
        "insert into source_documents (id, document_id, connector_id, display_name,"
            + " content_type, page_starts, document_hash) values (gen_random_uuid(), 'doc-1',"
            + " 'handbook', 'manual.pdf', 'application/pdf', '{0,100}', 'hash')");
    vectorStore.add(
        List.of(new Document("paged chunk", Map.of("document_id", "doc-1", "char_start", 150))));

    ToolResult result = run("--query=paged chunk");

    assertThat(result.body()).containsEntry("similarityThreshold", 0.75);
    Map<?, ?> first = (Map<?, ?>) results(result).get(0);
    assertThat(first.get("documentName")).isEqualTo("manual.pdf");
    assertThat(first.get("page")).isEqualTo(2);
    assertThat(first.get("passesThreshold")).isEqualTo(true);
  }

  @Test
  void aChunkWithoutASourceRowHasNullNameAndPage() {
    vectorStore.add(List.of(new Document("loose chunk", Map.of("source", "a"))));

    Map<?, ?> first = (Map<?, ?>) results(run("--query=loose chunk")).get(0);

    assertThat(first.containsKey("documentName")).isTrue();
    assertThat(first.get("documentName")).isNull();
    assertThat(first.get("page")).isNull();
  }

  private ToolResult run(String... arguments) {
    return tool.run(new DefaultApplicationArguments(arguments));
  }

  private static List<?> results(ToolResult result) {
    return (List<?>) result.body().get("results");
  }

  private static Map<?, ?> assertError(ToolResult result, int exitCode, String code) {
    assertThat(result.exitCode()).isEqualTo(exitCode);
    Map<?, ?> error = (Map<?, ?>) result.body().get("error");
    assertThat(error.get("code")).isEqualTo(code);
    return error;
  }
}

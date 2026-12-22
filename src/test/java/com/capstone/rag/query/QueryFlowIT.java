package com.capstone.rag.query;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.capstone.rag.documentloader.DocumentSource;
import com.capstone.rag.ingestion.IngestionService;
import com.capstone.rag.support.Documents;
import com.capstone.rag.support.FakeEmbeddingConfig;
import com.capstone.rag.support.FakeEmbeddingConfig.FakeEmbeddingModel;
import com.capstone.rag.support.IntegrationTest;
import com.capstone.rag.support.StubChatModel;
import com.capstone.rag.support.TestCallers;
import com.jayway.jsonpath.JsonPath;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

@IntegrationTest
@AutoConfigureMockMvc
@Import({FakeEmbeddingConfig.class, StubChatModel.Config.class})
class QueryFlowIT {

  private static final String FALLBACK = "I don't have enough information to answer this.";
  private static final Path ROOT = createRoot();

  @Autowired private MockMvc mvc;
  @Autowired private IngestionService ingestion;
  @Autowired private JdbcTemplate jdbc;
  @Autowired private StubChatModel chat;
  @Autowired private FakeEmbeddingModel embeddings;

  @DynamicPropertySource
  static void settings(DynamicPropertyRegistry registry) {
    String prefix = "rag.ingestion.connectors[0].";
    registry.add(prefix + "id", () -> "handbook");
    registry.add(prefix + "root", ROOT::toString);
    registry.add(prefix + "tenant-id", () -> "test-tenant");
    registry.add(prefix + "sensitivity-label", () -> "internal");
    registry.add(prefix + "allowed-roles", () -> "employee");
    registry.add("rag.retrieval.top-k", () -> "20");
    TestCallers.register(registry);
  }

  @BeforeEach
  void ingest() {
    chat.reset();
    embeddings.reset();
    // Every text gets one vector, except an unrelated question, which gets an orthogonal one.
    embeddings.vectorsBy(text -> basis(text.startsWith("unrelated") ? 1 : 0));
    ingestion.ingest(
        List.of(
            write("handbook.pdf", Documents.pdf(page(1), page(2), page(3))),
            write("slides.pptx", Documents.pptx(s -> {}, "Slide one words", "Slide two words")),
            write("leave.docx", Documents.docx(d -> {}, "Leave words")),
            write("faq.html", Documents.html("", "<p>Question words</p>"))));
  }

  @AfterEach
  void clean() {
    jdbc.update("delete from document_chunks");
    jdbc.update("delete from source_documents");
    jdbc.update("delete from ingestion_audit_records");
    jdbc.update("delete from retrieval_audit_records");
    embeddings.reset();
  }

  @Test
  void sourcesCarryNamesAndPagesPerFormat() throws Exception {
    chat.reply("Stub answer. [Sources: 1, 2, 3, 4, 5, 6, 7, 8, 9, 10]");
    String body = ask(TestCallers.KEY, "What is in the handbook?");

    List<Map<String, Object>> sources = JsonPath.read(body, "$.data.sources");
    Map<Object, List<Object>> pages =
        sources.stream()
            .collect(
                Collectors.groupingBy(
                    source -> source.get("documentName"),
                    Collectors.mapping(
                        source -> String.valueOf((Object) source.get("page")),
                        Collectors.toList())));
    assertThat(pages).containsOnlyKeys("handbook.pdf", "slides.pptx", "leave.docx", "faq.html");
    assertThat(pages.get("handbook.pdf")).contains("1", "2");
    assertThat(pages.get("slides.pptx")).containsOnly("1");
    assertThat(pages.get("leave.docx")).containsOnly("null");
    assertThat(pages.get("faq.html")).containsOnly("null");
    assertThat(audit("outcome")).containsExactly("answered");
  }

  @Test
  void nothingAboveTheThresholdIsTheFallbackWithoutAModelCall() throws Exception {
    String body = ask(TestCallers.KEY, "unrelated question");
    assertThat((String) JsonPath.read(body, "$.data.answer")).isEqualTo(FALLBACK);
    assertThat((List<?>) JsonPath.read(body, "$.data.sources")).isEmpty();
    assertThat(chat.prompts()).isEmpty();
    assertThat(audit("outcome")).containsExactly("no_context");
  }

  @Test
  void anotherTenantsCallerGetsNothing() throws Exception {
    String body = ask(TestCallers.OTHER_KEY, "What is in the handbook?");
    assertThat((String) JsonPath.read(body, "$.data.answer")).isEqualTo(FALLBACK);
    assertThat(chat.prompts()).isEmpty();
  }

  @Test
  void theAuditRowHoldsNoQuestionOrIdentity() throws Exception {
    ask(TestCallers.KEY, "Where is the handbook kept?");
    List<String> rows =
        jdbc.queryForList(
            "select row_to_json(r)::text from retrieval_audit_records r", String.class);
    assertThat(rows)
        .singleElement()
        .asString()
        .doesNotContain("Where is the handbook", "test-caller", "test-tenant");
  }

  private List<String> audit(String column) {
    return jdbc.queryForList("select " + column + " from retrieval_audit_records", String.class);
  }

  private String ask(String key, String question) throws Exception {
    return mvc.perform(
            post("/api/query")
                .header("Authorization", "Bearer " + key)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"question\":\"" + question + "\"}"))
        .andExpect(status().isOk())
        .andReturn()
        .getResponse()
        .getContentAsString();
  }

  private static float[] basis(int index) {
    float[] vector = new float[1024];
    vector[index] = 1f;
    return vector;
  }

  private static String page(int number) {
    return String.join(
        "\n",
        IntStream.rangeClosed(1, 40)
            .mapToObj(line -> "Section " + number + " line " + line + " of the test handbook.")
            .toList());
  }

  private static DocumentSource write(String name, byte[] content) {
    try {
      return new DocumentSource("handbook", Files.write(ROOT.resolve(name), content).toUri(), null);
    } catch (IOException failure) {
      throw new UncheckedIOException(failure);
    }
  }

  private static Path createRoot() {
    try {
      return Files.createTempDirectory("query-it");
    } catch (IOException failure) {
      throw new UncheckedIOException(failure);
    }
  }
}

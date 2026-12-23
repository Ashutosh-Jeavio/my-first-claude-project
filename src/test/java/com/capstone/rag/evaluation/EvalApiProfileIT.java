package com.capstone.rag.evaluation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.capstone.rag.config.Sha256;
import com.capstone.rag.documentloader.DocumentSource;
import com.capstone.rag.ingestion.IngestionService;
import com.capstone.rag.support.Documents;
import com.capstone.rag.support.FakeEmbeddingConfig;
import com.capstone.rag.support.FakeEmbeddingConfig.FakeEmbeddingModel;
import com.capstone.rag.support.IntegrationTest;
import com.capstone.rag.support.StubChatModel;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.core.env.Environment;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

@IntegrationTest
@ActiveProfiles("eval-api")
@AutoConfigureMockMvc
@Import({FakeEmbeddingConfig.class, StubChatModel.Config.class})
class EvalApiProfileIT {

  private static final Path ROOT = createRoot();
  private static final String KEY = "test-key-eval-000000000000000000000000000";

  @Autowired private MockMvc mvc;
  @Autowired private IngestionService ingestion;
  @Autowired private StubChatModel chat;
  @Autowired private FakeEmbeddingModel embeddings;
  @Autowired private Environment environment;

  @DynamicPropertySource
  static void settings(DynamicPropertyRegistry registry) {
    String prefix = "rag.ingestion.connectors[0].";
    registry.add(prefix + "id", () -> "handbook");
    registry.add(prefix + "root", ROOT::toString);
    registry.add(prefix + "tenant-id", () -> "eval");
    registry.add(prefix + "sensitivity-label", () -> "internal");
    registry.add(prefix + "allowed-roles", () -> "eval");
    registry.add("RAG_CALLER_RAG_EVAL_KEY_SHA256", () -> Sha256.hex(KEY));
  }

  @Test
  void theEvaluationCallerGetsASourcedAnswerAndNoKeyGets401() throws Exception {
    embeddings.vectorsBy(text -> firstBasisVector());
    chat.reply("Stub answer. [Sources: 1]");
    ingestion.ingest(List.of(document("leave.docx", Documents.docx(d -> {}, "Leave words"))));

    mvc.perform(
            post("/api/query")
                .header("Authorization", "Bearer " + KEY)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"question\":\"Leave?\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.sources[0].number").value(1));
    mvc.perform(
            post("/api/query")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"question\":\"Leave?\"}"))
        .andExpect(status().isUnauthorized());
    assertThat(environment.getProperty("server.address")).isEqualTo("127.0.0.1");
  }

  private static DocumentSource document(String name, byte[] content) {
    try {
      Path file = Files.write(ROOT.resolve(name), content);
      return new DocumentSource("handbook", file.toUri(), null);
    } catch (IOException failure) {
      throw new UncheckedIOException(failure);
    }
  }

  private static float[] firstBasisVector() {
    float[] vector = new float[1024];
    vector[0] = 1;
    return vector;
  }

  private static Path createRoot() {
    try {
      return Files.createTempDirectory("eval-api-it");
    } catch (IOException failure) {
      throw new UncheckedIOException(failure);
    }
  }
}

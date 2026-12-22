package com.capstone.rag.vectorstore;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.params.provider.Arguments.arguments;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

import com.capstone.rag.config.RagProperties;
import com.capstone.rag.config.SensitivityLabel;
import java.time.Duration;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.jdbc.core.JdbcTemplate;

class VectorStoreSearchValidationTest {

  private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
  private final VectorStoreService store =
      new VectorStoreService(
          jdbc,
          new RagProperties(
              new RagProperties.Chunking(512, 50),
              new RagProperties.Embedding(
                  "voyage-ai",
                  "voyage-3.5",
                  1024,
                  new RagProperties.Batch(128, 100_000),
                  new RagProperties.Retry(3, Duration.ofSeconds(1)))));

  static Stream<Arguments> incomplete() {
    Set<SensitivityLabel> labels = Set.of(SensitivityLabel.PUBLIC);
    Set<String> roles = Set.of("employee");
    return Stream.of(
        arguments(null, labels, roles, 5),
        arguments(" ", labels, roles, 5),
        arguments("t", null, roles, 5),
        arguments("t", Set.of(), roles, 5),
        arguments("t", labels, null, 5),
        arguments("t", labels, Set.of(), 5),
        arguments("t", labels, roles, 0));
  }

  @ParameterizedTest
  @MethodSource("incomplete")
  void aMissingFilterIsRejectedBeforeAnyQuery(
      String tenant, Set<SensitivityLabel> labels, Set<String> roles, int topK) {
    RetrievalQuery query = new RetrievalQuery(new float[1024], topK, 0.75, tenant, labels, roles);
    assertThatThrownBy(() -> store.search(query)).isInstanceOf(IllegalArgumentException.class);
    verifyNoInteractions(jdbc);
  }
}

package com.capstone.rag.evaluation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

class EvaluationDatasetTest {

  @Test
  void holds20To50TriplesWithIDontKnowCases() throws IOException {
    assertThat(entries()).hasSizeBetween(20, 50);
    assertThat(entries().stream().filter(e -> !e.path("is_answerable").asBoolean())).hasSize(5);
  }

  @Test
  void everySupportingTextIsInItsDocument() throws IOException {
    Map<String, String> documents = new HashMap<>();
    for (Path corpus : List.of(Path.of("eval/corpus"), Path.of("eval/corpus-long"))) {
      try (Stream<Path> files = Files.list(corpus)) {
        files
            .map(CorpusRenderer::parse)
            .forEach(s -> documents.put(s.fileName(), flat(String.join(" ", s.parts()))));
      }
    }
    for (JsonNode entry : entries()) {
      if (entry.path("is_answerable").asBoolean()) {
        assertThat(documents.get(entry.path("source_document").asText()))
            .as(entry.path("id").asText())
            .contains(flat(entry.path("ground_truth_context").asText()));
      }
    }
  }

  @Test
  void theFirstTwentyMatchTheTkt8Questions() throws IOException {
    List<EvaluationQuestion> earlier =
        new ObjectMapper()
            .readValue(
                Path.of("eval/questions.json").toFile(),
                new TypeReference<List<EvaluationQuestion>>() {});
    assertThat(entries().subList(0, 20))
        .extracting(
            e -> e.path("id").asText(),
            e -> e.path("question").asText(),
            e -> e.path("is_answerable").asBoolean())
        .containsExactlyElementsOf(
            earlier.stream().map(q -> tuple(q.id(), q.question(), q.isAnswerable())).toList());
  }

  private static String flat(String text) {
    return text.replaceAll("\\s+", " ");
  }

  private static List<JsonNode> entries() throws IOException {
    List<JsonNode> entries = new ArrayList<>();
    new ObjectMapper()
        .readTree(Path.of("src/test/resources/eval/eval-dataset.json").toFile())
        .forEach(entries::add);
    return entries;
  }
}

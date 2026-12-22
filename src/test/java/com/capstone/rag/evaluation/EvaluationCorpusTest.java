package com.capstone.rag.evaluation;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

class EvaluationCorpusTest {

  static final Path CORPUS = Path.of("eval/corpus");
  static final Path QUESTIONS = Path.of("eval/questions.json");

  @Test
  void tenAsciiDocumentsInFourFormats() throws IOException {
    List<Path> files = files();
    assertThat(files).hasSize(10);
    for (Path file : files) {
      assertThat(StandardCharsets.US_ASCII.newEncoder().canEncode(Files.readString(file)))
          .as(file.toString())
          .isTrue();
    }
    assertThat(
            files.stream()
                .map(file -> CorpusRenderer.parse(file).format())
                .collect(Collectors.groupingBy(format -> format, Collectors.counting())))
        .isEqualTo(Map.of("pdf", 3L, "docx", 3L, "pptx", 2L, "html", 2L));
  }

  @Test
  void twentyQuestionsPointAtExistingDocuments() throws IOException {
    List<EvaluationQuestion> questions =
        new ObjectMapper()
            .readValue(QUESTIONS.toFile(), new TypeReference<List<EvaluationQuestion>>() {});
    List<String> names =
        files().stream().map(file -> CorpusRenderer.parse(file).fileName()).toList();

    assertThat(questions).hasSize(20);
    assertThat(questions).extracting(EvaluationQuestion::id).doesNotHaveDuplicates();
    assertThat(questions.stream().filter(q -> !q.isAnswerable()))
        .hasSizeGreaterThanOrEqualTo(3)
        .allSatisfy(q -> assertThat(q.expectedDocuments()).isEmpty());
    assertThat(questions.stream().filter(EvaluationQuestion::isDomainSpecific))
        .hasSizeGreaterThanOrEqualTo(3);
    assertThat(questions.stream().filter(EvaluationQuestion::isAnswerable))
        .allSatisfy(q -> assertThat(names).containsAll(q.expectedDocuments()).isNotEmpty());
  }

  private static List<Path> files() throws IOException {
    try (Stream<Path> files = Files.list(CORPUS)) {
      return files.sorted().toList();
    }
  }
}

package com.capstone.rag.docs;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

class ComponentSpecFormatTest {

  private static final int MIN_LINES_PER_PART = 3;

  private static final List<String> HEADINGS =
      List.of(
          "## 1. Purpose & responsibility",
          "## 2. Interface",
          "## 3. Behaviour & rules",
          "## 4. Configuration",
          "## 5. Error handling",
          "## 6. Dependencies & data flow",
          "## 7. Acceptance criteria & test cases",
          "## Cross-review");

  record SpecExpectation(String file, List<String> requiredTerms) {}

  static Stream<SpecExpectation> specs() {
    return Stream.of(
        spec(
            "01-document-loader.md",
            "Tika",
            "RAG-01",
            "RAG-02",
            "RAG-03",
            "RAG-04",
            "RAG-05",
            "RAG-07",
            "RAG-08",
            "DATA-13",
            "LoadReport",
            "pageStarts",
            "rag.ingestion.connectors",
            "25MB"),
        spec(
            "02-chunking.md",
            "512",
            "50",
            "RAG-06",
            "RAG-10",
            "RAG-11",
            "5%",
            "RAG-13",
            "startOffset",
            "QuarantinedChunk"),
        spec(
            "03-embedding.md",
            "EmbeddingModel",
            "input_type",
            "document",
            "batch",
            "DATA-13",
            "isRetryable"),
        spec(
            "04-vector-store.md",
            "document_chunks",
            "tenant_id",
            "sensitivity_label",
            "allowed_roles",
            "RAG-04",
            "DATA-14",
            "DATA-03",
            "DATA-08",
            "ingestion_audit_records",
            "quarantined_items",
            "similarityThreshold"),
        spec(
            "05-query-embedding.md",
            "QueryEmbedder",
            "input_type",
            "query",
            "RAG-20",
            "RAG-22",
            "256"),
        spec(
            "06-retrieval.md",
            "RAG-14",
            "RAG-15",
            "RAG-17",
            "RAG-21",
            "30",
            "300",
            "429",
            "RAG-23",
            "RAG-24",
            "90 days",
            "DATA-03",
            "RetrievalResult",
            "source_documents"),
        spec(
            "07-context-builder.md",
            "RAG-16",
            "DATA-12",
            "PI-12",
            "PI-13",
            "PI-17",
            "8,000",
            "PI-02",
            "low",
            "medium",
            "ContextEntry"),
        spec(
            "08-generation.md",
            "Gemini 2.5 Flash",
            "ChatClient",
            "PI-14",
            "PI-15",
            "PI-20",
            "PI-21",
            "PI-23",
            "PI-24",
            "256",
            "50,000",
            "DATA-11",
            "DATA-33",
            "timeout",
            "thinking-budget",
            "Never call the Gemini API directly - always go through Spring AI abstraction."));
  }

  @ParameterizedTest
  @MethodSource("specs")
  void followsTheSevenPartFormat(SpecExpectation spec) throws IOException {
    String text = read(spec);
    List<String> lines = text.lines().toList();

    assertThat(lines).containsSubsequence(HEADINGS.toArray(String[]::new));
    for (int part = 0; part < HEADINGS.size() - 1; part++) {
      List<String> body =
          lines.subList(
              lines.indexOf(HEADINGS.get(part)) + 1, lines.indexOf(HEADINGS.get(part + 1)));
      assertThat(body.stream().filter(line -> !line.isBlank()).count())
          .as(HEADINGS.get(part))
          .isGreaterThanOrEqualTo(MIN_LINES_PER_PART);
    }
    assertThat(text).doesNotContain("TBD", "TODO", "FIXME");
    assertThat(text.substring(text.indexOf("## Cross-review")))
        .contains("Author pair:", "Reviewer pair:", "Date:", "Outcome:", "Notes:");
  }

  @ParameterizedTest
  @MethodSource("specs")
  void statesTheSecurityValuesThisTicketFixed(SpecExpectation spec) throws IOException {
    assertThat(read(spec)).contains(spec.requiredTerms().toArray(String[]::new));
  }

  private static SpecExpectation spec(String file, String... requiredTerms) {
    return new SpecExpectation(file, List.of(requiredTerms));
  }

  private static String read(SpecExpectation spec) throws IOException {
    return Files.readString(Path.of("docs/components", spec.file()));
  }
}

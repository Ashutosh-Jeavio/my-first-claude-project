package com.capstone.rag.docs;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;

class RagDiagnosisDocTest {

  @Test
  void everyPatternHasACorrectiveAction() throws IOException {
    List<String> rows =
        Files.readAllLines(Path.of("docs/evaluation/rag-diagnosis.md")).stream()
            .filter(line -> line.startsWith("|"))
            .toList();
    for (String pattern :
        List.of(
            "Low precision, high faithfulness",
            "High precision, low faithfulness",
            "Both low",
            "Both high, low relevancy",
            "Many wrong refusals",
            "High faithfulness, low completeness",
            "Low appropriate uncertainty",
            "Run `incomplete`")) {
      assertThat(rows)
          .as(pattern)
          .anySatisfy(row -> {
            String[] cells = row.split("\\|");
            assertThat(cells[1].strip()).isEqualTo(pattern);
            assertThat(cells[3].strip()).isNotEmpty();
          });
    }
  }
}

package com.capstone.rag.evaluation;

import static org.assertj.core.api.Assertions.assertThat;

import com.capstone.rag.config.IngestionProperties;
import com.capstone.rag.config.ScreeningProperties;
import com.capstone.rag.documentloader.DocumentLoaderService;
import com.capstone.rag.documentloader.DocumentSource;
import com.capstone.rag.documentloader.LoadedDocument;
import com.capstone.rag.documentloader.SourceLocator;
import com.capstone.rag.screening.HiddenTextDetector;
import com.capstone.rag.screening.InjectionScanner;
import com.capstone.rag.screening.SensitiveDataRedactor;
import com.capstone.rag.support.TestConnectors;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class CorpusRendererTest {

  @TempDir Path output;

  @Test
  void everyRenderedFileLoadsCleanWithItsPages() throws IOException {
    List<Path> files = new CorpusRenderer().render(EvaluationCorpusTest.CORPUS, output);
    IngestionProperties properties = TestConnectors.properties(output);
    DocumentLoaderService loader =
        new DocumentLoaderService(
            new SourceLocator(properties),
            properties,
            new HiddenTextDetector(),
            new InjectionScanner(),
            new SensitiveDataRedactor(new ScreeningProperties("IN")));

    assertThat(files).hasSize(10);
    for (Path file : files) {
      LoadedDocument document = loader.load(new DocumentSource("handbook", file.toUri(), null));
      assertThat(document.text()).as(file.toString()).doesNotContain("REDACTED");
      String name = file.getFileName().toString();
      if (name.endsWith(".pdf") || name.endsWith(".pptx")) {
        assertThat(document.pageStarts()).as(name).hasSize(2);
      }
    }
  }
}

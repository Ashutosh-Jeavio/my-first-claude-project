package com.capstone.rag.evaluation;

import static org.assertj.core.api.Assertions.assertThat;

import com.capstone.rag.chunking.ChunkingResult;
import com.capstone.rag.chunking.TestChunkers;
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
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.knuddels.jtokkit.Encodings;
import com.knuddels.jtokkit.api.Encoding;
import com.knuddels.jtokkit.api.EncodingType;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class LongCorpusTest {

  private static final Encoding ENCODING =
      Encodings.newLazyEncodingRegistry().getEncoding(EncodingType.CL100K_BASE);

  private static final Path LONG = Path.of("eval/corpus-long");

  @TempDir Path output;

  @Test
  void fourAsciiDocumentsWhosePdfPagesFit() throws IOException {
    List<Path> files = files();
    assertThat(files).hasSize(4);
    assertThat(files)
        .extracting(f -> CorpusRenderer.parse(f).format())
        .containsExactlyInAnyOrder("pdf", "pdf", "docx", "html");
    for (Path file : files) {
      assertThat(StandardCharsets.US_ASCII.newEncoder().canEncode(Files.readString(file))).isTrue();
      CorpusRenderer.Source source = CorpusRenderer.parse(file);
      if (source.format().equals("pdf")) {
        source
            .parts()
            .forEach(p -> assertThat(CorpusRenderer.wrapped(p)).hasSizeLessThanOrEqualTo(40));
      }
    }
  }

  @Test
  void eachGivesThreeCleanChunksAndThreeFactsNeedTheOverlap() throws IOException {
    IngestionProperties properties = TestConnectors.properties(output);
    DocumentLoaderService loader =
        new DocumentLoaderService(
            new SourceLocator(properties),
            properties,
            new HiddenTextDetector(),
            new InjectionScanner(),
            new SensitiveDataRedactor(new ScreeningProperties("IN")));
    List<String> needOverlap = new ArrayList<>();
    StringBuilder positions = new StringBuilder();
    for (Path file : new CorpusRenderer().render(LONG, output)) {
      LoadedDocument document = loader.load(new DocumentSource("handbook", file.toUri(), null));
      assertThat(document.text()).doesNotContain("REDACTED");
      List<String> at50 = chunks(document, 50);
      List<String> at10 = chunks(document, 10);
      assertThat(at50).as(file.toString()).hasSizeGreaterThanOrEqualTo(3);
      for (String fact : facts(file.getFileName().toString())) {
        positions.append(tokenStart(document.text(), fact)).append(' ').append(fact).append('\n');
        if (at50.stream().anyMatch(c -> c.contains(fact))
            && at10.stream().noneMatch(c -> c.contains(fact))) {
          needOverlap.add(fact);
        }
      }
    }
    assertThat(needOverlap)
        .as("token position of each fact:\n%s", positions)
        .hasSizeGreaterThanOrEqualTo(3);
  }

  private static List<Path> files() throws IOException {
    try (Stream<Path> files = Files.list(LONG)) {
      return files.sorted().toList();
    }
  }

  private static List<String> chunks(LoadedDocument document, int overlap) {
    ChunkingResult result = TestChunkers.chunker(512, overlap).chunk(document);
    assertThat(result.quarantined()).isEmpty();
    return result.accepted().stream().map(c -> flat(c.text())).toList();
  }

  private static List<String> facts(String name) throws IOException {
    List<String> facts = new ArrayList<>();
    for (JsonNode entry :
        new ObjectMapper()
            .readTree(Path.of("src/test/resources/eval/eval-dataset.json").toFile())) {
      if (entry.path("source_document").asText().equals(name)) {
        facts.add(flat(entry.path("ground_truth_context").asText()));
      }
    }
    assertThat(facts).as(name).hasSize(3);
    return facts;
  }

  private static int tokenStart(String text, String fact) {
    String words =
        Arrays.stream(fact.split(" ")).map(Pattern::quote).collect(Collectors.joining("\\s+"));
    Matcher matcher = Pattern.compile(words).matcher(text);
    assertThat(matcher.find()).as(fact).isTrue();
    return ENCODING.countTokensOrdinary(text.substring(0, matcher.start()));
  }

  private static String flat(String text) {
    return text.replaceAll("\\s+", " ");
  }
}

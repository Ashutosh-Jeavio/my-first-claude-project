package com.capstone.rag.docs;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

class ClaudeMdContentTest {

  private static final Path PACKAGES = Path.of("src/main/java/com/capstone/rag");

  private static final List<String> COMPONENTS =
      List.of(
          "documentloader",
          "chunking",
          "embedding",
          "vectorstore",
          "queryembedding",
          "retrieval",
          "contextbuilder",
          "generation");

  private static final List<String> SPECS =
      List.of(
          "docs/components/01-document-loader.md",
          "docs/components/02-chunking.md",
          "docs/components/03-embedding.md",
          "docs/components/04-vector-store.md",
          "docs/components/05-query-embedding.md",
          "docs/components/06-retrieval.md",
          "docs/components/07-context-builder.md",
          "docs/components/08-generation.md");

  private static final Pattern CONNECTION_SETTING =
      Pattern.compile("(?i)(api-key|password|username|url)\\s*[:=]\\s*(\\S+)");

  @Test
  void rootClaudeMdHasTheRequiredSections() throws IOException {
    assertThat(root().lines())
        .contains(
            "## Stack",
            "## Maven commands",
            "## PGVector (Docker)",
            "## Spring AI config keys",
            "## Module map",
            "## Chunking defaults",
            "## Invariants",
            "## Tools");
  }

  @Test
  void rootClaudeMdStatesTheAcceptanceContent() throws IOException {
    assertThat(root())
        .contains(
            "Never call the Gemini API directly - always go through Spring AI abstraction.",
            "docker run -p 5432:5432 -e POSTGRES_PASSWORD=$PGVECTOR_PASSWORD ankane/pgvector",
            "512",
            "50",
            "Java 21",
            "Spring Boot 3.5",
            "Spring AI 1.1",
            "./mvnw verify",
            ".claude/tools.json");
  }

  @Test
  void configKeysAreEnvReferencesOnly() throws IOException {
    Matcher matcher = CONNECTION_SETTING.matcher(root());
    int settings = 0;
    while (matcher.find()) {
      settings++;
      assertThat(matcher.group(2)).matches("\\$\\{?[A-Z0-9_]+\\}?");
    }
    assertThat(settings).isPositive();
  }

  @Test
  void moduleMapListsEveryPackageAndItsSpec() throws IOException {
    String root = root();

    COMPONENTS.forEach(name -> assertThat(root).contains("`" + name + "`"));
    assertThat(root).contains("`tools`").contains(SPECS.toArray(String[]::new));
  }

  @Test
  void everyPackageHasAClaudeMdWithTheStandardSections() throws IOException {
    for (int index = 0; index < COMPONENTS.size(); index++) {
      assertThat(packageNotes(COMPONENTS.get(index))).contains(SPECS.get(index));
    }
    assertThat(packageNotes("tools")).contains(".claude/tools.json");
  }

  @Test
  void mavenCommandsSeparateUnitAndIntegrationRuns() throws IOException {
    assertThat(root()).contains("`./mvnw verify -P integration`", "unit tests");
  }

  @Test
  void listsTheIngestionPackagesToolsAndSettings() throws IOException {
    assertThat(root())
        .contains(
            "`ingestion`",
            "`screening`",
            "scripts/tools/inspect_chunks.sh",
            "scripts/tools/run_ingestion_test.sh",
            "rag.ingestion.connectors",
            "rag.embedding.batch",
            "SimpleVectorStore");
    assertThat(packageNotes("ingestion")).contains("RAG-05");
    assertThat(packageNotes("screening")).contains("RAG-06");
  }

  @Test
  void listsTheQueryPackagesSettingsAndCommands() throws IOException {
    assertThat(root())
        .contains(
            "`query`",
            "`security`",
            "`web`",
            "`evaluation`",
            "RAG_AUDIT_HMAC_KEY",
            "rag.retrieval.top-k",
            "rag.generation.timeout",
            "POST /api/query",
            "scripts/new_api_key.sh",
            "scripts/eval/run_query_eval.sh",
            "re-ingest");
    for (String name : List.of("query", "security", "web", "evaluation")) {
      assertThat(packageNotes(name)).isNotBlank();
    }
  }

  @Test
  void listsTheEvaluationSidecarAndItsVoyageException() throws IOException {
    assertThat(root())
        .contains(
            "Only `VoyageEmbeddingModel` calls Voyage over HTTP; the evaluation sidecar (`eval/sidecar`) may too, for scoring only.",
            "scripts/tools/run_rag_evals.sh",
            "scripts/eval/run_full_eval.sh",
            "ragas_eval.py",
            "rag.evaluation.mode",
            "ANTHROPIC_API_KEY",
            "RAG_EVAL_API_KEY");
    assertThat(packageNotes("evaluation")).contains("ingest-only", "eval-api", "TKT-9");
  }

  private static String packageNotes(String name) throws IOException {
    String notes = Files.readString(PACKAGES.resolve(name).resolve("CLAUDE.md"));
    assertThat(notes.lines())
        .contains(
            "## Role", "## Spec", "## Allowed dependencies", "## Forbidden", "## Security rules");
    return notes;
  }

  private static String root() throws IOException {
    return Files.readString(Path.of("CLAUDE.md"));
  }
}

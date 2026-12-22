package com.capstone.rag.docs;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

class ArchitectureDocTest {

  private static final Pattern MERMAID_BLOCK = Pattern.compile("(?s)```mermaid\\R(.*?)```");

  @Test
  void containsAMermaidBlockNamingAllEightComponents() throws IOException {
    assertThat(diagram())
        .contains(
            "DocumentLoader",
            "Chunking",
            "Embedding",
            "VectorStore",
            "QueryEmbedding",
            "Retrieval",
            "ContextBuilder",
            "Generation");
  }

  @Test
  void showsTheExternalSystemsInsideTheDiagram() throws IOException {
    assertThat(diagram()).contains("Voyage AI", "Gemini", "PostgreSQL", "Tika");
  }

  @Test
  void hasIngestionAndQuerySections() throws IOException {
    String document = document();

    assertThat(document.lines()).contains("## Ingestion flow", "## Query flow");
    String queryFlow = document.substring(document.indexOf("## Query flow"));
    assertThat(queryFlow).containsPattern("Retrieval reads the VectorStore[^.]*filters");
  }

  private static String diagram() throws IOException {
    Matcher matcher = MERMAID_BLOCK.matcher(document());
    assertThat(matcher.find()).as("a mermaid block").isTrue();
    return matcher.group(1);
  }

  private static String document() throws IOException {
    return Files.readString(Path.of("docs/architecture/rag-architecture.md"));
  }
}

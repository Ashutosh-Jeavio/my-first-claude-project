package com.capstone.rag.tools;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ToolsJsonTest {

  private static final List<String> TOOL_NAMES =
      List.of(
          "check_pgvector",
          "get_embedding_model_info",
          "query_vectors",
          "inspect_chunks",
          "run_ingestion_test");

  @Test
  void declaresTheToolsWithExistingScripts() throws IOException {
    Map<String, JsonNode> tools = new LinkedHashMap<>();
    new ObjectMapper()
        .readTree(Files.readString(Path.of(".claude/tools.json")))
        .path("tools")
        .forEach(tool -> tools.put(tool.path("name").asText(), tool));

    assertThat(tools.keySet()).containsExactlyElementsOf(TOOL_NAMES);
    tools.forEach((name, tool) -> {
      assertThat(tool.path("description").asText()).isNotBlank();
      assertThat(tool.path("input_schema").path("type").asText()).isEqualTo("object");
      assertThat(tool.path("command").asText()).isEqualTo("scripts/tools/" + name + ".sh");
      assertThat(Path.of(tool.path("command").asText())).isRegularFile();
    });
    JsonNode schema = tools.get("query_vectors").path("input_schema");
    assertThat(schema.path("required").toString()).isEqualTo("[\"query\"]");
    JsonNode topK = schema.path("properties").path("topK");
    assertThat(topK.path("minimum").asInt()).isEqualTo(1);
    assertThat(topK.path("maximum").asInt()).isEqualTo(20);
    assertThat(topK.path("default").asInt()).isEqualTo(5);
  }

  @Test
  void scriptsHaveUnixLineEndingsAndQuoteTheirArguments() throws IOException {
    assertThat(script("_common")).doesNotContain("\r").doesNotContain("eval");
    for (String name : TOOL_NAMES) {
      assertThat(script(name))
          .doesNotContain("\r")
          .doesNotContain("eval")
          .contains("run_tool " + name + " \"$@\"");
    }
  }

  private static String script(String name) throws IOException {
    return Files.readString(Path.of("scripts/tools", name + ".sh"));
  }
}

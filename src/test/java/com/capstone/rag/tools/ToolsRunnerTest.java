package com.capstone.rag.tools;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.DefaultApplicationArguments;

class ToolsRunnerTest {

  private final ObjectMapper objectMapper = new ObjectMapper();
  private final ByteArrayOutputStream stdout = new ByteArrayOutputStream();
  private ToolsRunner runner;

  @Test
  void printsOneJsonLineAndKeepsTheExitCode() {
    run(echo(() -> new ToolResult(0, Map.of("ok", true))), "--tool=echo");

    assertThat(output()).isEqualTo("{\"ok\":true}" + System.lineSeparator());
    assertThat(runner.getExitCode()).isZero();
  }

  @Test
  void printsNonAsciiTextAsUtf8() {
    run(echo(() -> new ToolResult(0, Map.of("query", "café 検索"))), "--tool=echo");

    assertThat(output()).contains("café 検索");
  }

  @Test
  void unknownToolIsAValidationError() throws Exception {
    run(echo(() -> new ToolResult(0, Map.of())), "--tool=nope");

    assertError("VALIDATION_ERROR", 2);
  }

  @Test
  void missingToolIsAValidationError() throws Exception {
    run(echo(() -> new ToolResult(0, Map.of())));

    assertError("VALIDATION_ERROR", 2);
  }

  @Test
  void toolNameWithoutAValueIsAValidationError() throws Exception {
    run(echo(() -> new ToolResult(0, Map.of())), "--tool");

    assertError("VALIDATION_ERROR", 2);
  }

  @Test
  void aThrowingToolIsReportedWithoutSecretsOrStackTrace() throws Exception {
    run(
        echo(() -> {
          throw new IllegalStateException("bad password=abc");
        }),
        "--tool=echo");

    assertThat(assertError("TOOL_FAILED", 1).path("error").path("message").asText())
        .doesNotContain("abc")
        .doesNotContain("\tat ");
  }

  private void run(DeveloperTool tool, String... args) {
    runner =
        new ToolsRunner(
            List.of(tool), objectMapper, new PrintStream(stdout, true, StandardCharsets.UTF_8));
    runner.run(new DefaultApplicationArguments(args));
  }

  private JsonNode assertError(String code, int exitCode) throws Exception {
    assertThat(output().lines()).hasSize(1);
    JsonNode body = objectMapper.readTree(output());
    assertThat(body.path("error").path("code").asText()).isEqualTo(code);
    assertThat(runner.getExitCode()).isEqualTo(exitCode);
    return body;
  }

  private String output() {
    return stdout.toString(StandardCharsets.UTF_8);
  }

  private static DeveloperTool echo(Supplier<ToolResult> result) {
    return new DeveloperTool() {
      @Override
      public String name() {
        return "echo";
      }

      @Override
      public ToolResult run(ApplicationArguments arguments) {
        return result.get();
      }
    };
  }
}

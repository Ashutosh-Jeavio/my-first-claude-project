package com.capstone.rag.tools;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.ExitCodeGenerator;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/** Runs the tool named by {@code --tool} and prints its result as one line of JSON. */
@Component
@Profile("tools")
public class ToolsRunner implements ApplicationRunner, ExitCodeGenerator {

  private static final String TOOL_OPTION = "tool";

  private final List<DeveloperTool> tools;
  private final ObjectMapper objectMapper;
  private final PrintStream stdout;
  private int exitCode;

  @Autowired
  public ToolsRunner(List<DeveloperTool> tools, ObjectMapper objectMapper) {
    // UTF-8 whatever the console's code page is, so non-ASCII chunk text stays intact.
    this(tools, objectMapper, new PrintStream(System.out, true, StandardCharsets.UTF_8));
  }

  ToolsRunner(List<DeveloperTool> tools, ObjectMapper objectMapper, PrintStream stdout) {
    this.tools = tools;
    this.objectMapper = objectMapper;
    this.stdout = stdout;
  }

  @Override
  public void run(ApplicationArguments arguments) {
    ToolResult result = execute(arguments);
    exitCode = result.exitCode();
    stdout.println(toJson(result));
  }

  @Override
  public int getExitCode() {
    return exitCode;
  }

  private ToolResult execute(ApplicationArguments arguments) {
    List<String> requested = arguments.getOptionValues(TOOL_OPTION);
    return tools.stream()
        .filter(tool -> requested != null && requested.contains(tool.name()))
        .findFirst()
        .map(tool -> runSafely(tool, arguments))
        .orElseGet(this::unknownTool);
  }

  private ToolResult runSafely(DeveloperTool tool, ApplicationArguments arguments) {
    try {
      return tool.run(arguments);
    } catch (RuntimeException failure) {
      return ToolResult.error(ToolResult.FAILURE, "TOOL_FAILED", ErrorText.reason(failure));
    }
  }

  private ToolResult unknownTool() {
    String names =
        tools.stream().map(DeveloperTool::name).sorted().collect(Collectors.joining(", "));
    return ToolResult.error(
        ToolResult.INVALID_INPUT, "VALIDATION_ERROR", "--tool must be one of: " + names);
  }

  private String toJson(ToolResult result) {
    try {
      return objectMapper.writeValueAsString(result.body());
    } catch (JsonProcessingException failure) {
      throw new IllegalStateException("The tool result could not be written as JSON", failure);
    }
  }
}

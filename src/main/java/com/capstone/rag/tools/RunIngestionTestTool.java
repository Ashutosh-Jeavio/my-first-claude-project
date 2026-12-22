package com.capstone.rag.tools;

import java.io.IOException;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.ApplicationArguments;
import org.springframework.stereotype.Component;
import org.xml.sax.SAXException;

/** Reports one test class's result from its report files. It never runs Maven. */
@Component
public class RunIngestionTestTool implements DeveloperTool {

  private static final Pattern TEST_CLASS = Pattern.compile("^[A-Z][A-Za-z0-9_]*(Test|IT)$");

  private final Path targetDirectory;

  @Autowired
  public RunIngestionTestTool() {
    this(Path.of("target"));
  }

  RunIngestionTestTool(Path targetDirectory) {
    this.targetDirectory = targetDirectory;
  }

  @Override
  public String name() {
    return "run_ingestion_test";
  }

  @Override
  public ToolResult run(ApplicationArguments arguments) {
    List<String> values = arguments.getOptionValues("test-class");
    String testClass = values == null || values.isEmpty() ? "" : values.get(0);
    if (!TEST_CLASS.matcher(testClass).matches()) {
      return ToolResult.error(
          ToolResult.INVALID_INPUT,
          "VALIDATION_ERROR",
          "--test-class must be a class name ending in Test or IT");
    }
    try {
      return report(testClass, TestReportReader.read(targetDirectory, testClass));
    } catch (IOException | SAXException unreadable) {
      return ToolResult.error(
          ToolResult.FAILURE, "REPORT_UNREADABLE", "A test report could not be read");
    }
  }

  private static ToolResult report(String testClass, TestReportReader.Totals totals) {
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("testClass", testClass);
    if (totals.tests == 0) {
      body.put("status", "NOT_FOUND");
      return new ToolResult(ToolResult.INVALID_INPUT, body);
    }
    boolean passed = totals.failed == 0 && totals.errors == 0;
    body.put("status", passed ? "PASSED" : "FAILED");
    body.put("tests", totals.tests);
    body.put("passed", totals.passed());
    body.put("failed", totals.failed);
    body.put("errors", totals.errors);
    body.put("skipped", totals.skipped);
    body.put("durationSeconds", totals.roundedSeconds());
    body.put("failures", totals.failures);
    return new ToolResult(passed ? ToolResult.SUCCESS : ToolResult.FAILURE, body);
  }
}

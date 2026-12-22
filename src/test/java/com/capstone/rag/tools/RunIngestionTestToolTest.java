package com.capstone.rag.tools;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.DefaultApplicationArguments;

class RunIngestionTestToolTest {

  @TempDir Path target;

  @Test
  void sumsSurefireAndFailsafeReports() throws IOException {
    report(
        "surefire-reports",
        "<testsuite tests='2' failures='0' errors='0' skipped='0' time='1.0'/>");
    report(
        "failsafe-reports",
        "<testsuite tests='4' failures='0' errors='0' skipped='1' time='40.2'/>");
    ToolResult result = run("--test-class=DemoIT");
    assertThat(result.exitCode()).isZero();
    assertThat(result.body())
        .containsEntry("status", "PASSED")
        .containsEntry("tests", 6)
        .containsEntry("passed", 5)
        .containsEntry("skipped", 1)
        .containsEntry("durationSeconds", 41.2);
  }

  @Test
  void reportsFailuresAndErrorsWithShortMessages() throws IOException {
    report(
        "surefire-reports",
        "<testsuite tests='2' failures='1' errors='1' skipped='0' time='1'>"
            + "<testcase name='a'><failure type='AssertionError' message='"
            + "x".repeat(600)
            + "'/></testcase>"
            + "<testcase name='b'><error type='IllegalState' message='boom'/></testcase>"
            + "</testsuite>");
    ToolResult result = run("--test-class=DemoIT");
    assertThat(result.exitCode()).isEqualTo(1);
    assertThat(result.body()).containsEntry("status", "FAILED");
    List<?> failures = (List<?>) result.body().get("failures");
    assertThat(failures).extracting("test").containsExactly("a", "b");
    assertThat((String) ((Map<?, ?>) failures.get(0)).get("message")).hasSize(500);
  }

  @Test
  void noReportIsNotFound() {
    ToolResult result = run("--test-class=MissingTest");
    assertThat(result.exitCode()).isEqualTo(2);
    assertThat(result.body()).containsEntry("status", "NOT_FOUND");
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "--test-class=../x",
        "--test-class=demoTest",
        "--test-class=Demo",
        "--test-class="
      })
  void badNamesAreRefused(String argument) {
    assertThat(run(argument).exitCode()).isEqualTo(2);
    assertThat(run(argument).body().toString()).contains("VALIDATION_ERROR");
  }

  @Test
  void externalEntitiesAreNotResolved() throws IOException {
    Path secret = Files.writeString(target.resolve("secret.txt"), "test-secret-value");
    report(
        "surefire-reports",
        "<!DOCTYPE t [<!ENTITY x SYSTEM '"
            + secret.toUri()
            + "'>]>"
            + "<testsuite tests='1' failures='1' errors='0' skipped='0' time='1'>"
            + "<testcase name='a'><failure type='T'>&x;</failure></testcase></testsuite>");
    ToolResult result = run("--test-class=DemoIT");
    assertThat(result.exitCode()).isEqualTo(1);
    assertThat(result.body().toString())
        .contains("REPORT_UNREADABLE")
        .doesNotContain("test-secret-value");
  }

  private void report(String folder, String xml) throws IOException {
    Path directory = Files.createDirectories(target.resolve(folder));
    Files.writeString(directory.resolve("TEST-com.capstone.rag.DemoIT.xml"), xml);
  }

  private ToolResult run(String argument) {
    return new RunIngestionTestTool(target).run(new DefaultApplicationArguments(argument));
  }
}

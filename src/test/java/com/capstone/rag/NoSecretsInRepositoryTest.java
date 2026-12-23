package com.capstone.rag;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

class NoSecretsInRepositoryTest {

  private static final int BINARY_SNIFF_BYTES = 8_000;

  private static final List<Pattern> SECRET_FORMATS =
      List.of(
          Pattern.compile("\\bpa-[A-Za-z0-9_-]{20,}"), // Voyage-style key
          Pattern.compile("AIza[0-9A-Za-z_-]{35}"), // Google API key
          Pattern.compile("\\bghp_[A-Za-z0-9]{36}"), // GitHub token
          Pattern.compile("\\bAKIA[0-9A-Z]{16}"), // AWS access key id
          Pattern.compile("\\bsk-[A-Za-z0-9]{20,}"), // generic secret key
          Pattern.compile("\\bsk-ant-[A-Za-z0-9_-]{20,}"), // Anthropic key
          Pattern.compile("-----BEGIN [A-Z ]*PRIVATE KEY-----"), // PEM private key
          Pattern.compile("jdbc:[a-z0-9]+://[^\\s/:@]+:[^\\s/@]+@")); // credentialed JDBC URL

  @Test
  void noFileThatWouldBeCommittedContainsAKnownSecretFormat() throws Exception {
    List<String> findings = new ArrayList<>();
    List<Path> files = committableFiles();
    for (Path file : files) {
      textOf(file).ifPresent(text -> scan(file, text, findings));
    }

    assertThat(files).isNotEmpty();
    assertThat(findings).isEmpty();
  }

  @Test
  void gitignoreCoversEnvFilesKeyFilesAndBuildOutput() throws IOException {
    Path gitignore = Path.of(".gitignore");

    assertThat(gitignore).exists();
    assertThat(Files.readAllLines(gitignore))
        .contains(".env*", "!.env.example", "target/", "*.pem", "*.key");
  }

  @Test
  void anthropicKeysAreRecognised() {
    String fake = "sk-" + "ant-api03-" + "testfake".repeat(4);
    assertThat(SECRET_FORMATS).anyMatch(pattern -> pattern.matcher(fake).find());
  }

  private static void scan(Path file, String text, List<String> findings) {
    List<String> lines = text.lines().toList();
    for (int index = 0; index < lines.size(); index++) {
      for (Pattern pattern : SECRET_FORMATS) {
        if (pattern.matcher(lines.get(index)).find()) {
          findings.add(file + " line " + (index + 1) + " matches " + pattern.pattern());
        }
      }
    }
  }

  private static List<Path> committableFiles() throws IOException, InterruptedException {
    Process git =
        new ProcessBuilder("git", "ls-files", "--cached", "--others", "--exclude-standard", "-z")
            .redirectError(ProcessBuilder.Redirect.INHERIT)
            .start();
    byte[] output = git.getInputStream().readAllBytes();
    assertThat(git.waitFor()).as("git ls-files must run in the project root").isZero();
    return Arrays.stream(new String(output, StandardCharsets.UTF_8).split("\0"))
        .filter(name -> !name.isEmpty())
        .map(Path::of)
        .filter(Files::isRegularFile)
        .toList();
  }

  private static Optional<String> textOf(Path file) throws IOException {
    byte[] bytes = Files.readAllBytes(file);
    for (int index = 0; index < Math.min(bytes.length, BINARY_SNIFF_BYTES); index++) {
      if (bytes[index] == 0) {
        return Optional.empty();
      }
    }
    try {
      return Optional.of(
          StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString());
    } catch (CharacterCodingException notText) {
      return Optional.empty();
    }
  }
}

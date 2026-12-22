package com.capstone.rag.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;
import org.springframework.util.unit.DataSize;

class IngestionPropertiesTest {

  @Configuration(proxyBeanMethods = false)
  @EnableConfigurationProperties(IngestionProperties.class)
  static class Config {}

  @TempDir Path root;

  private ApplicationContextRunner runner() {
    return new ApplicationContextRunner().withUserConfiguration(Config.class);
  }

  private String[] connector(String index, String id, String rootDir) {
    String prefix = "rag.ingestion.connectors[" + index + "].";
    return new String[] {
      prefix + "id=" + id,
      prefix + "root=" + rootDir,
      prefix + "tenant-id=test-tenant",
      prefix + "sensitivity-label=internal",
      prefix + "allowed-roles=employee"
    };
  }

  @Test
  void defaultsAllowNothing() {
    runner()
        .run(context -> {
          IngestionProperties p = context.getBean(IngestionProperties.class);
          assertThat(p.maxFileSize()).isEqualTo(DataSize.ofMegabytes(25));
          assertThat(p.maxExtractedChars()).isEqualTo(5_000_000);
          assertThat(p.maxBatchSize()).isEqualTo(50);
          assertThat(p.connectors()).isEmpty();
          assertThat(p.retention().period()).isEqualTo(Duration.ofDays(90));
        });
  }

  @Test
  void aCompleteConnectorIsFoundByItsId() {
    runner()
        .withPropertyValues(connector("0", "handbook", root.toString()))
        .run(context -> {
          IngestionProperties p = context.getBean(IngestionProperties.class);
          assertThat(p.connector("handbook"))
              .get()
              .extracting(IngestionProperties.Connector::sensitivityLabel)
              .isEqualTo(SensitivityLabel.INTERNAL);
          assertThat(p.connector("other")).isEmpty();
        });
  }

  @ParameterizedTest
  @ValueSource(strings = {"tenant-id=", "allowed-roles=", "id=", "sensitivity-label=secret"})
  void aConnectorMissingAnAccessFieldFailsStartup(String broken) {
    runner()
        .withPropertyValues(connector("0", "handbook", root.toString()))
        .withPropertyValues("rag.ingestion.connectors[0]." + broken)
        .run(context -> assertThat(context).hasFailed());
  }

  @Test
  void aMissingRootFailsWithoutPrintingThePath() {
    String missing = root.resolve("nope-dir").toString();
    runner()
        .withPropertyValues(connector("0", "handbook", missing))
        .run(context -> {
          assertThat(context).hasFailed();
          assertThat(context.getStartupFailure()).hasStackTraceContaining("connectors[0]");
          assertThat(context.getStartupFailure().getCause().getCause().getMessage())
              .doesNotContain("nope-dir");
        });
  }

  @Test
  void theExtractedTextCapCanBeChangedButNotSwitchedOff() {
    runner()
        .withPropertyValues("rag.ingestion.max-extracted-chars=1000")
        .run(context ->
            assertThat(context.getBean(IngestionProperties.class).maxExtractedChars())
                .isEqualTo(1000));
    // -1 means "no limit" to the underlying text handler, so it must not get through.
    for (String off : new String[] {"0", "-1"}) {
      runner()
          .withPropertyValues("rag.ingestion.max-extracted-chars=" + off)
          .run(context -> assertThat(context).hasFailed());
    }
  }

  @Test
  void duplicateIdsFail() {
    runner()
        .withPropertyValues(connector("0", "a", root.toString()))
        .withPropertyValues(connector("1", "a", root.toString()))
        .run(context -> assertThat(context).hasFailed());
  }
}

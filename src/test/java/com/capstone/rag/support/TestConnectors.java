package com.capstone.rag.support;

import com.capstone.rag.config.IngestionProperties;
import com.capstone.rag.config.SensitivityLabel;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Set;
import org.springframework.util.unit.DataSize;

/** Ingestion settings with one local connector, for unit tests. */
public final class TestConnectors {

  private TestConnectors() {}

  public static IngestionProperties properties(Path root) {
    return properties(root, 5_000_000);
  }

  public static IngestionProperties properties(Path root, int maxExtractedChars) {
    return new IngestionProperties(
        DataSize.ofMegabytes(25),
        maxExtractedChars,
        50,
        List.of(
            new IngestionProperties.Connector(
                "handbook",
                root.toString(),
                "test-tenant",
                SensitivityLabel.INTERNAL,
                Set.of("employee"))),
        new IngestionProperties.Retention(Duration.ofDays(90), "0 30 3 * * *"));
  }
}

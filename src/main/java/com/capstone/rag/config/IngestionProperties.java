package com.capstone.rag.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.util.unit.DataSize;
import org.springframework.validation.annotation.Validated;

/** Document sources and ingestion limits, bound from {@code rag.ingestion.*}. */
@ConfigurationProperties("rag.ingestion")
@Validated
public record IngestionProperties(
    @DefaultValue("25MB") @NotNull DataSize maxFileSize,
    @DefaultValue("5000000") @Min(1) int maxExtractedChars,
    @DefaultValue("50") @Min(1) int maxBatchSize,
    @DefaultValue List<@Valid Connector> connectors,
    @DefaultValue @Valid Retention retention) {

  public Optional<Connector> connector(String id) {
    return connectors.stream().filter(connector -> connector.id().equals(id)).findFirst();
  }

  @AssertTrue(message = "rag.ingestion.connectors ids must be unique")
  public boolean isConnectorIdUnique() {
    return connectors.stream().map(Connector::id).distinct().count() == connectors.size();
  }

  /** One allowlisted folder and the access tags its documents carry (RAG-01, RAG-04). */
  public record Connector(
      @NotBlank String id,
      @NotBlank String root,
      @NotBlank String tenantId,
      @NotNull SensitivityLabel sensitivityLabel,
      @NotEmpty Set<@NotBlank String> allowedRoles) {

    // The message names the property only: a configured path is never printed.
    @AssertTrue(message = "the connector root must be an existing directory")
    public boolean isRootAnExistingDirectory() {
      if (root == null || root.isBlank()) {
        return true;
      }
      try {
        return Files.isDirectory(Path.of(root));
      } catch (InvalidPathException notAPath) {
        return false;
      }
    }
  }

  /** How long audit and quarantine rows are kept, and when the purge runs (DATA-03). */
  public record Retention(
      @DefaultValue("90d") @NotNull Duration period,
      @DefaultValue("0 30 3 * * *") @NotBlank String cron) {}
}

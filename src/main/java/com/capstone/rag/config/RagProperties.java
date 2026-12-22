package com.capstone.rag.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

/** Settings shared by the RAG components, bound from {@code rag.*}. */
@ConfigurationProperties("rag")
@Validated
public record RagProperties(
    @NotNull @Valid Chunking chunking, @NotNull @Valid Embedding embedding) {

  public record Chunking(@Min(1) int size, @Min(0) int overlap) {

    @AssertTrue(message = "rag.chunking.overlap must be smaller than rag.chunking.size")
    public boolean isOverlapSmallerThanSize() {
      return overlap < size;
    }
  }

  public record Embedding(
      @NotBlank String provider,
      @NotBlank String model,
      @Min(1) int dimensions,
      @DefaultValue @Valid Batch batch,
      @DefaultValue @Valid Retry retry) {}

  /** Per-request caps. The upper bounds are Voyage's limits for {@code voyage-3.5}. */
  public record Batch(
      @DefaultValue("128") @Min(1) @Max(1000) int maxInputs,
      @DefaultValue("100000") @Min(1) @Max(320000) int maxTokens) {}

  /** {@code maxAttempts} counts the retries after the first call. */
  public record Retry(
      @DefaultValue("3") @Min(0) int maxAttempts,
      @DefaultValue("1s") @NotNull Duration initialBackoff) {}
}

package com.capstone.rag.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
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
      @NotBlank String provider, @NotBlank String model, @Min(1) int dimensions) {}
}

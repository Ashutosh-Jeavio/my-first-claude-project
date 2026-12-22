package com.capstone.rag.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

/** Retrieval limits, bound from {@code rag.retrieval.*}. */
@ConfigurationProperties("rag.retrieval")
@Validated
public record RetrievalProperties(
    @DefaultValue("5") @Min(1) @Max(20) int topK,
    @DefaultValue("0.75") @DecimalMin("0.0") @DecimalMax("1.0") double similarityThreshold,
    @DefaultValue @Valid RateLimit rateLimit) {

  /** Requests allowed in one minute (RAG-21). */
  public record RateLimit(
      @DefaultValue("30") @Min(1) int perCaller, @DefaultValue("300") @Min(1) int perTenant) {}
}

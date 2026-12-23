package com.capstone.rag.config;

import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

/** What the {@code eval} profile does, bound from {@code rag.evaluation.*}. */
@ConfigurationProperties("rag.evaluation")
@Validated
public record EvaluationProperties(@DefaultValue("full") @NotNull Mode mode) {

  /** {@code FULL} runs the query evaluation; {@code INGEST_ONLY} loads the documents and stops. */
  public enum Mode {
    FULL,
    INGEST_ONLY
  }
}

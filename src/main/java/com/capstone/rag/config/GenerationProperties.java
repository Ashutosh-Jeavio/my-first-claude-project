package com.capstone.rag.config;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

/** Generation limits, bound from {@code rag.generation.*}. */
@ConfigurationProperties("rag.generation")
@Validated
public record GenerationProperties(
    @DefaultValue("8000") @Min(1) @Max(8000) int maxContextTokens,
    @DefaultValue("I don't have enough information to answer this.") @NotBlank
        String fallbackAnswer,
    @DefaultValue("30s") @NotNull Duration timeout) {

  private static final Duration SHORTEST = Duration.ofSeconds(1);
  private static final Duration LONGEST = Duration.ofSeconds(120);

  @AssertTrue(message = "rag.generation.timeout must be between 1s and 120s")
  public boolean isTimeoutInRange() {
    return timeout == null || (timeout.compareTo(SHORTEST) >= 0 && timeout.compareTo(LONGEST) <= 0);
  }
}

package com.capstone.rag.embedding;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

/** Connection settings for the Voyage AI API, bound from {@code rag.embedding.voyage.*}. */
@ConfigurationProperties("rag.embedding.voyage")
@Validated
public record VoyageProperties(
    @NotBlank @Pattern(regexp = "^https://\\S+$") String baseUrl,
    @NotBlank String apiKey,
    @DefaultValue("5s") Duration connectTimeout,
    @DefaultValue("30s") Duration readTimeout) {

  @Override
  public String toString() {
    return "VoyageProperties[baseUrl=%s, apiKey=***, connectTimeout=%s, readTimeout=%s]"
        .formatted(baseUrl, connectTimeout, readTimeout);
  }
}

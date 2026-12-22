package com.capstone.rag.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

/** HTTP settings, bound from {@code rag.web.*}. */
@ConfigurationProperties("rag.web")
@Validated
public record WebProperties(@DefaultValue @Valid Cors cors) {

  /** Cross-origin access; empty means none (SPRING-09). */
  public record Cors(@DefaultValue List<String> allowedOrigins) {

    @AssertTrue(message = "rag.web.cors.allowed-origins must list exact origins, never a wildcard")
    public boolean isOriginListExact() {
      return allowedOrigins.stream().noneMatch(origin -> origin.contains("*"));
    }
  }
}

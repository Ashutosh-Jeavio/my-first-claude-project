package com.capstone.rag.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

/** The callers that may use the API, bound from {@code rag.security.*}. Empty means none. */
@ConfigurationProperties("rag.security")
@Validated
public record SecurityProperties(@DefaultValue List<@Valid Caller> callers) {

  @AssertTrue(message = "rag.security.callers ids must be unique")
  public boolean isCallerIdUnique() {
    return callers.stream().map(Caller::id).distinct().count() == callers.size();
  }

  @AssertTrue(message = "rag.security.callers key hashes must be unique")
  public boolean isKeyHashUnique() {
    return callers.stream().map(Caller::keySha256).distinct().count() == callers.size();
  }

  /** One caller: the SHA-256 of its API key and what it may see. */
  public record Caller(
      @NotBlank String id,
      String keySha256,
      @NotBlank String tenantId,
      @NotNull SensitivityLabel clearance,
      @NotEmpty Set<@NotBlank String> roles) {

    private static final Pattern SHA_256_HEX = Pattern.compile("^[0-9a-f]{64}$");

    // Checked here so a binding failure never prints the configured value.
    @AssertTrue(message = "key-sha256 must be 64 lowercase hex characters")
    public boolean isKeyHashWellFormed() {
      return keySha256 != null && SHA_256_HEX.matcher(keySha256).matches();
    }

    @Override
    public String toString() {
      return "Caller[id=" + id + "]";
    }
  }
}

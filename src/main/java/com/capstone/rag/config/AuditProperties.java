package com.capstone.rag.config;

import jakarta.validation.constraints.AssertTrue;
import java.nio.charset.StandardCharsets;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/** The key that hashes questions and identities for the audit, bound from {@code rag.audit.*}. */
@ConfigurationProperties("rag.audit")
@Validated
public record AuditProperties(String hmacKey) {

  private static final int MIN_KEY_BYTES = 32;

  // Checked here so a binding failure never prints the key.
  @AssertTrue(message = "rag.audit.hmac-key must be at least 32 bytes")
  public boolean isHmacKeyLongEnough() {
    return hmacKey != null && hmacKey.getBytes(StandardCharsets.UTF_8).length >= MIN_KEY_BYTES;
  }

  @Override
  public String toString() {
    return "AuditProperties[hmacKey=hidden]";
  }
}

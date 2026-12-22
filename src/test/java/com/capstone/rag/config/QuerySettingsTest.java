package com.capstone.rag.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;

class QuerySettingsTest {

  private static final String AUDIT_KEY = "rag.audit.hmac-key=test-audit-key-0123456789-0123456789";
  private static final String HASH_A = "a".repeat(64);
  private static final String HASH_B = "b".repeat(64);

  @Configuration(proxyBeanMethods = false)
  @EnableConfigurationProperties({
    RetrievalProperties.class,
    GenerationProperties.class,
    SecurityProperties.class,
    AuditProperties.class,
    WebProperties.class
  })
  static class Settings {}

  private final ApplicationContextRunner runner =
      new ApplicationContextRunner().withUserConfiguration(Settings.class);

  @Test
  void defaults() {
    runner
        .withPropertyValues(AUDIT_KEY)
        .run(context -> {
          RetrievalProperties retrieval = context.getBean(RetrievalProperties.class);
          assertThat(retrieval.topK()).isEqualTo(5);
          assertThat(retrieval.similarityThreshold()).isEqualTo(0.75);
          assertThat(retrieval.rateLimit()).isEqualTo(new RetrievalProperties.RateLimit(30, 300));
          GenerationProperties generation = context.getBean(GenerationProperties.class);
          assertThat(generation.timeout()).isEqualTo(Duration.ofSeconds(30));
          assertThat(generation.maxContextTokens()).isEqualTo(8000);
          assertThat(generation.fallbackAnswer())
              .isEqualTo("I don't have enough information to answer this.");
          assertThat(context.getBean(SecurityProperties.class).callers()).isEmpty();
          assertThat(context.getBean(WebProperties.class).cors().allowedOrigins()).isEmpty();
        });
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "rag.retrieval.top-k=21",
        "rag.retrieval.top-k=0",
        "rag.retrieval.similarity-threshold=1.5",
        "rag.retrieval.rate-limit.per-caller=0",
        "rag.generation.timeout=121s",
        "rag.generation.timeout=500ms",
        "rag.generation.max-context-tokens=8001",
        "rag.web.cors.allowed-origins=*"
      })
  void anOutOfRangeValueFailsStartup(String property) {
    runner.withPropertyValues(AUDIT_KEY, property).run(context -> assertThat(context).hasFailed());
  }

  @Test
  void aBadKeyHashFailsWithoutPrintingTheValue() {
    runner
        .withPropertyValues(AUDIT_KEY)
        .withPropertyValues(caller(0, "bot", "not-a-hash-fake"))
        .run(context -> {
          assertThat(context).hasFailed();
          assertThat(trace(context.getStartupFailure()))
              .contains("rag.security")
              .doesNotContain("not-a-hash-fake");
        });
  }

  @Test
  void aShortAuditKeyFailsWithoutPrintingTheValue() {
    runner
        .withPropertyValues("rag.audit.hmac-key=short-fake-key")
        .run(context -> {
          assertThat(context).hasFailed();
          assertThat(trace(context.getStartupFailure()))
              .contains("rag.audit")
              .doesNotContain("short-fake-key");
        });
  }

  @Test
  void duplicateCallerIdsFailStartup() {
    runner
        .withPropertyValues(AUDIT_KEY)
        .withPropertyValues(caller(0, "bot", HASH_A))
        .withPropertyValues(caller(1, "bot", HASH_B))
        .run(context -> assertThat(context).hasFailed());
  }

  @Test
  void duplicateKeyHashesFailStartup() {
    runner
        .withPropertyValues(AUDIT_KEY)
        .withPropertyValues(caller(0, "bot", HASH_A))
        .withPropertyValues(caller(1, "other", HASH_A))
        .run(context -> assertThat(context).hasFailed());
  }

  @Test
  void aValidCallerIsBoundAndItsHashIsNeverPrinted() {
    runner
        .withPropertyValues(AUDIT_KEY)
        .withPropertyValues(caller(0, "bot", HASH_A))
        .run(context -> {
          SecurityProperties security = context.getBean(SecurityProperties.class);
          assertThat(security.callers()).hasSize(1);
          assertThat(security.toString()).doesNotContain(HASH_A);
        });
  }

  @Test
  void allowedUpToIncludesEveryLabelAtOrBelow() {
    assertThat(SensitivityLabel.INTERNAL.allowedUpTo())
        .containsExactly(SensitivityLabel.PUBLIC, SensitivityLabel.INTERNAL);
  }

  @Test
  void aCallerWithoutRolesHasNone() {
    assertThat(new CallerIdentity("c", "t", SensitivityLabel.PUBLIC, null).roles()).isEmpty();
  }

  private static String[] caller(int index, String id, String hash) {
    String prefix = "rag.security.callers[" + index + "].";
    return new String[] {
      prefix + "id=" + id,
      prefix + "key-sha256=" + hash,
      prefix + "tenant-id=t",
      prefix + "clearance=internal",
      prefix + "roles=employee"
    };
  }

  private static String trace(Throwable failure) {
    StringWriter out = new StringWriter();
    failure.printStackTrace(new PrintWriter(out));
    return out.toString();
  }
}

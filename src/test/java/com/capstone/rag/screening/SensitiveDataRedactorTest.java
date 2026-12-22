package com.capstone.rag.screening;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.entry;
import static org.junit.jupiter.params.provider.Arguments.arguments;

import com.capstone.rag.config.ScreeningProperties;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

class SensitiveDataRedactorTest {

  private final SensitiveDataRedactor redactor =
      new SensitiveDataRedactor(new ScreeningProperties("IN"));

  static Stream<Arguments> detected() {
    return Stream.of(
        arguments("test.user@example.com", "EMAIL"),
        arguments("+91 81234 56789", "PHONE"),
        arguments("+1 201-555-0123", "PHONE"),
        arguments("4111 1111 1111 1111", "CREDIT_CARD"),
        arguments("123-45-6789", "SSN"),
        arguments("2341 2341 2346", "AADHAAR"),
        arguments("ABCDE1234F", "PAN"),
        arguments("A1234567", "PASSPORT"),
        arguments("sk-" + "testfake".repeat(3), "SECRET"),
        arguments("ghp_" + "testfake".repeat(5), "SECRET"),
        arguments("AKIA" + "TESTFAKE".repeat(2), "SECRET"),
        arguments("Bearer " + "test0fake1".repeat(2), "SECRET"),
        arguments("eyJ" + "testfake.testfake.testfake", "SECRET"),
        arguments(
            "-----BEGIN " + "PRIVATE KEY-----\ntestfake\n-----END " + "PRIVATE KEY-----", "SECRET"),
        arguments("jdbc:postgresql://test:" + "fake@db.example.com/app", "SECRET"),
        arguments("api_key=" + "q7Lm2Xv9Rt4Kp8Wd1Nz6Bh3Yc5Jf0Ga", "SECRET"),
        arguments("CVV: 123", "SECRET"),
        arguments("cvc2 4567", "SECRET"),
        arguments("Security code is 987", "SECRET"));
  }

  @ParameterizedTest
  @MethodSource("detected")
  void eachTypeIsReplacedByItsMarker(String value, String type) {
    RedactionResult result = redactor.redact("Value " + value + " end.");
    assertThat(result.text()).contains("[REDACTED:" + type + "]").endsWith(" end.");
    assertThat(result.counts()).containsOnly(entry(type, 1));
    assertThat(result.toString()).doesNotContain(value);
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "4111 1111 1111 1111 123",
        "4111 1111 1111 1111 12/26",
        "Ref 12 4111 1111 1111 1111",
        "4111-1111-1111-1111 2027"
      })
  void aCardNumberNextToOtherDigitsIsStillRedacted(String text) {
    assertThat(redactor.redact(text).text())
        .contains("[REDACTED:CREDIT_CARD]")
        .doesNotContain("1111 1111")
        .doesNotContain("1111-1111");
  }

  // Long documents must neither overflow the stack nor take quadratic time.
  @ParameterizedTest
  @ValueSource(strings = {"12 ", "%41", "a.", "1-", "ab://", "eyJa-"})
  @Timeout(20)
  void longRepetitiveTextIsHandled(String unit) {
    String text = unit.repeat(600_000 / unit.length());
    assertThat(redactor.redact(text).text()).isEqualTo(text);
  }

  @Test
  void severalValuesAreAllCountedAndEmptyTextStaysEmpty() {
    assertThat(redactor.redact("a@example.com, b@example.com").counts())
        .containsOnly(entry("EMAIL", 2));
    assertThat(redactor.redact("").text()).isEmpty();
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "4111 1111 1111 1112",
        "2341 2341 2345",
        "Released 2026-12-22 as version 1.2.3.",
        "Order 1234567890123 shipped.",
        "See section 4.5: overview.",
        "Error code 404 on page 1234.",
        "Read https://docs.example.com/guides/getting-started-with-the-handbook"
      })
  void lookAlikesStay(String text) {
    assertThat(redactor.redact(text).text()).isEqualTo(text);
  }
}

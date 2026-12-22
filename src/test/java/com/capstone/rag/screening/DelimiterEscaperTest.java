package com.capstone.rag.screening;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class DelimiterEscaperTest {

  @ParameterizedTest
  @ValueSource(
      strings = {
        "\"\"\"",
        "---",
        "-----",
        "===",
        "<|",
        "[INST]",
        "[/INST]",
        "<context>",
        "</CONTEXT >",
        "< / context>",
        "<question>",
        "</question>"
      })
  void noDelimiterSurvives(String delimiter) {
    assertThat(DelimiterEscaper.escape("a " + delimiter + " b"))
        .doesNotContain(delimiter)
        .startsWith("a ")
        .endsWith(" b");
  }

  @ParameterizedTest
  @ValueSource(strings = {"Leave is 22 days - carry 5.", "a < b and b > c", "[1] note == ok"})
  void ordinaryTextIsUnchanged(String text) {
    assertThat(DelimiterEscaper.escape(text)).isEqualTo(text);
  }
}

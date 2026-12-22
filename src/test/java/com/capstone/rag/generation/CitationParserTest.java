package com.capstone.rag.generation;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class CitationParserTest {

  private static final String FALLBACK = "I don't have enough information to answer this.";

  @Test
  void keepsKnownNumbersSortedAndUnique() {
    assertThat(parse("A. [Sources: 3, 1, 9, 1]"))
        .isEqualTo(new Answer("A. [Sources: 1, 3]", List.of(1, 3), false));
  }

  @Test
  void movesALooselyWrittenListToTheEnd() {
    assertThat(parse("A. [ sources : 2 ] More."))
        .isEqualTo(new Answer("A. More. [Sources: 2]", List.of(2), false));
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "A. [Sources: 9]",
        "A.",
        "[Sources: 1]",
        "A. [Sources: one]",
        "A. [Sources: 99999999999]",
        "I don\u2019t have enough information to answer this [Sources: 1]"
      })
  void anythingUncheckableIsTheFallback(String output) {
    assertThat(parse(output)).isEqualTo(new Answer(FALLBACK, List.of(), true));
  }

  private static Answer parse(String output) {
    return CitationParser.parse(output, Set.of(1, 2, 3), FALLBACK);
  }
}

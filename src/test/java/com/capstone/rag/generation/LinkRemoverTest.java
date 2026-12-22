package com.capstone.rag.generation;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class LinkRemoverTest {

  @ParameterizedTest
  @ValueSource(
      strings = {
        "![x](https://evil.example.com/?d=1)",
        "[docs](http://evil.example.com)",
        "https://evil.example.com/a",
        "www.evil.example.com",
        "//evil.example.com/p",
        "data:text/html,abc",
        "<img src=x>",
        "[ref]: http://evil.example.com/x"
      })
  void everyKindOfLinkIsReplaced(String link) {
    assertThat(LinkRemover.remove("a " + link)).isEqualTo("a [link removed]");
  }

  @ParameterizedTest
  @ValueSource(strings = {"Thirty days. [Sources: 1, 3]", "metadata: none", "Note: a // b"})
  void ordinaryTextIsUnchanged(String text) {
    assertThat(LinkRemover.remove(text)).isEqualTo(text);
  }

  @Test
  @Timeout(5)
  void aLongUnclosedRunStaysFast() {
    LinkRemover.remove("[".repeat(100_000) + "<a ".repeat(10_000) + "//a".repeat(10_000));
  }
}

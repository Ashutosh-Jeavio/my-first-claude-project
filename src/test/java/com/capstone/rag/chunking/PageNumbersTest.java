package com.capstone.rag.chunking;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

class PageNumbersTest {

  @Test
  void thePageIsTheLastOneStartingAtOrBeforeTheOffset() {
    List<Integer> starts = List.of(0, 100, 101);
    assertThat(PageNumbers.pageAt(starts, 0)).isEqualTo(1);
    assertThat(PageNumbers.pageAt(starts, 99)).isEqualTo(1);
    assertThat(PageNumbers.pageAt(starts, 100)).isEqualTo(2);
    assertThat(PageNumbers.pageAt(starts, 5000)).isEqualTo(3);
    assertThat(PageNumbers.pageAt(List.of(), 5)).isNull();
    assertThat(PageNumbers.pageAt(null, 5)).isNull();
  }
}

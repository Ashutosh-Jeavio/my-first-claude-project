package com.capstone.rag.evaluation;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class CallPacerTest {

  private Instant now = Instant.parse("2026-01-01T00:00:00Z");

  private final Clock clock =
      new Clock() {
        @Override
        public ZoneId getZone() {
          return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
          return this;
        }

        @Override
        public Instant instant() {
          return now;
        }
      };

  @Test
  void callsAreSpacedByTheInterval() {
    List<Duration> pauses = new ArrayList<>();
    CallPacer pacer =
        new CallPacer(
            Duration.ofSeconds(2),
            pause -> {
              pauses.add(pause);
              now = now.plus(pause);
            },
            clock);

    pacer.await();
    assertThat(pauses).isEmpty();

    now = now.plusMillis(500);
    pacer.await();
    assertThat(pauses).containsExactly(Duration.ofMillis(1500));

    now = now.plusSeconds(5);
    pacer.await();
    assertThat(pauses).hasSize(1);
  }
}

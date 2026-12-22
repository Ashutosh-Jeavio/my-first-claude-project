package com.capstone.rag.evaluation;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

/** Spaces calls so that the run stays under the rate limit it shares with real callers. */
final class CallPacer {

  interface Pause {
    void pause(Duration duration);
  }

  private final Duration interval;
  private final Pause pause;
  private final Clock clock;
  private Instant previous;

  CallPacer(Duration interval, Pause pause, Clock clock) {
    this.interval = interval;
    this.pause = pause;
    this.clock = clock;
  }

  void await() {
    if (previous != null) {
      Duration wait = interval.minus(Duration.between(previous, clock.instant()));
      if (wait.isPositive()) {
        pause.pause(wait);
      }
    }
    previous = clock.instant();
  }
}

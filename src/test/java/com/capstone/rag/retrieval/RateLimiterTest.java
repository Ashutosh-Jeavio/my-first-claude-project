package com.capstone.rag.retrieval;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.capstone.rag.config.CallerIdentity;
import com.capstone.rag.config.RetrievalProperties;
import com.capstone.rag.config.SensitivityLabel;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Set;
import java.util.stream.IntStream;
import org.assertj.core.api.InstanceOfAssertFactories;
import org.junit.jupiter.api.Test;

class RateLimiterTest {

  private final MutableClock clock = new MutableClock(Instant.parse("2026-01-01T10:00:15Z"));
  private final RateLimiter limiter =
      new RateLimiter(
          new RetrievalProperties(5, 0.75, new RetrievalProperties.RateLimit(30, 300)), clock);

  @Test
  void the31stCallOfACallerInAMinuteIsRefused() {
    use(caller("a"), 30);
    assertThatThrownBy(() -> limiter.acquire(caller("a")))
        .asInstanceOf(InstanceOfAssertFactories.type(RateLimitExceededException.class))
        .extracting(RateLimitExceededException::retryAfterSeconds)
        .isEqualTo(45L);
  }

  @Test
  void the301stCallOfATenantIsRefused() {
    for (int index = 0; index < 10; index++) {
      use(caller("c" + index), 30);
    }
    assertThatThrownBy(() -> limiter.acquire(caller("eleventh")))
        .isInstanceOf(RateLimitExceededException.class);
  }

  @Test
  void aNewWindowStartsAgain() {
    use(caller("a"), 30);
    clock.now = clock.now.plusSeconds(45);
    assertThatCode(() -> limiter.acquire(caller("a"))).doesNotThrowAnyException();
  }

  @Test
  void aRefusedCallDoesNotUseTheTenantsAllowance() {
    use(caller("a"), 30);
    for (int index = 0; index < 300; index++) {
      assertThatThrownBy(() -> limiter.acquire(caller("a")))
          .isInstanceOf(RateLimitExceededException.class);
    }
    assertThatCode(() -> limiter.acquire(caller("b"))).doesNotThrowAnyException();
  }

  @Test
  void concurrentCallsNeverExceedTheLimit() {
    long accepted =
        IntStream.range(0, 200)
            .parallel()
            .filter(call -> {
              try {
                limiter.acquire(caller("a"));
                return true;
              } catch (RateLimitExceededException refused) {
                return false;
              }
            })
            .count();
    assertThat(accepted).isEqualTo(30);
  }

  private void use(CallerIdentity caller, int times) {
    for (int call = 0; call < times; call++) {
      limiter.acquire(caller);
    }
  }

  private static CallerIdentity caller(String id) {
    return new CallerIdentity(id, "tenant", SensitivityLabel.INTERNAL, Set.of("employee"));
  }

  private static final class MutableClock extends Clock {

    private Instant now;

    MutableClock(Instant now) {
      this.now = now;
    }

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
  }
}

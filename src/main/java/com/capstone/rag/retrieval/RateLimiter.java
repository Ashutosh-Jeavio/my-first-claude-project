package com.capstone.rag.retrieval;

import com.capstone.rag.config.CallerIdentity;
import com.capstone.rag.config.RetrievalProperties;
import java.time.Clock;
import java.util.HashMap;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * Fixed one-minute windows in memory, so it holds for one instance only. The maps hold at most the
 * configured callers and their tenants.
 */
@Component
public class RateLimiter {

  private static final int WINDOW_SECONDS = 60;

  private final int perCaller;
  private final int perTenant;
  private final Clock clock;
  private final Map<String, Integer> byCaller = new HashMap<>();
  private final Map<String, Integer> byTenant = new HashMap<>();
  private long window;

  @Autowired
  public RateLimiter(RetrievalProperties properties) {
    this(properties, Clock.systemUTC());
  }

  RateLimiter(RetrievalProperties properties, Clock clock) {
    this.perCaller = properties.rateLimit().perCaller();
    this.perTenant = properties.rateLimit().perTenant();
    this.clock = clock;
  }

  /** Counts one request, or refuses it without counting it. */
  public synchronized void acquire(CallerIdentity caller) {
    long second = clock.instant().getEpochSecond();
    if (second / WINDOW_SECONDS != window) {
      window = second / WINDOW_SECONDS;
      byCaller.clear();
      byTenant.clear();
    }
    if (byCaller.getOrDefault(caller.callerId(), 0) >= perCaller
        || byTenant.getOrDefault(caller.tenantId(), 0) >= perTenant) {
      throw new RateLimitExceededException(WINDOW_SECONDS - second % WINDOW_SECONDS);
    }
    byCaller.merge(caller.callerId(), 1, Integer::sum);
    byTenant.merge(caller.tenantId(), 1, Integer::sum);
  }
}

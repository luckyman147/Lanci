package tn.lanci.marketplace.app.limit;

import java.time.Clock;
import java.time.Duration;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;

/**
 * A token bucket per key: a bucket holds {@code limit} tokens and is refilled evenly over the window, so a
 * burst up to the limit is fine and then the pace is limited. Kept in memory: with several copies of the
 * service each copy counts for itself (the gateway's limit in front is the shared one).
 */
@Component
public class RateLimiter {

  /** {@code retryAfterSeconds} is 0 when allowed. */
  public record Decision(boolean allowed, int limit, int remaining, long retryAfterSeconds) {}

  private static final class Bucket {
    double tokens;
    long lastMillis;
    long windowMillis;
  }

  private static final int SWEEP_ABOVE = 10_000;

  private final Clock clock;
  private final ConcurrentHashMap<String, Bucket> buckets = new ConcurrentHashMap<>();

  RateLimiter(Clock clock) {
    this.clock = clock;
  }

  public Decision tryAcquire(String key, int limit, Duration window) {
    long now = clock.millis();
    if (buckets.size() > SWEEP_ABOVE) {
      sweep(now);
    }
    Bucket bucket = buckets.computeIfAbsent(key, k -> new Bucket());
    synchronized (bucket) {
      if (bucket.windowMillis == 0) { // new bucket: starts full
        bucket.tokens = limit;
        bucket.lastMillis = now;
        bucket.windowMillis = window.toMillis();
      }
      double perMilli = (double) limit / window.toMillis();
      bucket.tokens = Math.min(limit, bucket.tokens + Math.max(0, now - bucket.lastMillis) * perMilli);
      bucket.lastMillis = now;
      if (bucket.tokens >= 1) {
        bucket.tokens -= 1;
        return new Decision(true, limit, (int) Math.floor(bucket.tokens), 0);
      }
      long wait = (long) Math.ceil((1 - bucket.tokens) / perMilli / 1000.0);
      return new Decision(false, limit, 0, Math.max(1, wait));
    }
  }

  /** Forgets buckets that have been idle for two windows (they would be full again anyway). */
  private void sweep(long now) {
    buckets.entrySet().removeIf(e -> now - e.getValue().lastMillis > 2 * e.getValue().windowMillis);
  }
}

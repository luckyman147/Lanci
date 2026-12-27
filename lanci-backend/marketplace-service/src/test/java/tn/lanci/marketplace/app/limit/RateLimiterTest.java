package tn.lanci.marketplace.app.limit;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import tn.lanci.marketplace.app.limit.RateLimiter.Decision;
import tn.lanci.marketplace.support.MutableClock;

class RateLimiterTest {

  private static final Duration MINUTE = Duration.ofMinutes(1);

  private final MutableClock clock = new MutableClock(Instant.parse("2030-01-01T10:00:00Z"));
  private final RateLimiter limiter = new RateLimiter(clock);

  @Test
  void allowsABurstUpToTheLimitThenRefusesAndSaysHowLongToWait() {
    for (int used = 1; used <= 5; used++) {
      Decision d = limiter.tryAcquire("browse|a", 5, MINUTE);
      assertThat(d.allowed()).isTrue();
      assertThat(d.remaining()).isEqualTo(5 - used);
      assertThat(d.limit()).isEqualTo(5);
    }
    Decision refused = limiter.tryAcquire("browse|a", 5, MINUTE);
    assertThat(refused.allowed()).isFalse();
    assertThat(refused.remaining()).isZero();
    assertThat(refused.retryAfterSeconds()).isBetween(1L, 12L); // one token every 12 seconds
  }

  @Test
  void tokensComeBackEvenlyOverTheWindow() {
    for (int i = 0; i < 6; i++) {
      limiter.tryAcquire("k", 6, MINUTE);
    }
    assertThat(limiter.tryAcquire("k", 6, MINUTE).allowed()).isFalse();
    clock.advance(Duration.ofSeconds(10)); // one token per 10 seconds
    assertThat(limiter.tryAcquire("k", 6, MINUTE).allowed()).isTrue();
    assertThat(limiter.tryAcquire("k", 6, MINUTE).allowed()).isFalse();
    clock.advance(Duration.ofMinutes(5)); // never more than the limit, however long the pause
    int allowed = 0;
    while (limiter.tryAcquire("k", 6, MINUTE).allowed()) {
      allowed++;
    }
    assertThat(allowed).isEqualTo(6);
  }

  @Test
  void everyKeyHasItsOwnBucket() {
    limiter.tryAcquire("browse|user:1", 1, MINUTE);
    assertThat(limiter.tryAcquire("browse|user:1", 1, MINUTE).allowed()).isFalse();
    assertThat(limiter.tryAcquire("browse|user:2", 1, MINUTE).allowed()).isTrue();
    assertThat(limiter.tryAcquire("apply|user:1", 1, MINUTE).allowed()).isTrue();
  }

  @Test
  void aHugeNumberOfIdleKeysIsCleanedUp() {
    for (int i = 0; i < 10_002; i++) {
      limiter.tryAcquire("ip:" + i, 5, MINUTE);
    }
    clock.advance(Duration.ofMinutes(3));
    assertThat(limiter.tryAcquire("ip:new", 5, MINUTE).allowed()).isTrue(); // triggers the clean-up
    assertThat(limiter.tryAcquire("ip:0", 5, MINUTE).remaining()).isEqualTo(4); // a forgotten key starts full
  }
}

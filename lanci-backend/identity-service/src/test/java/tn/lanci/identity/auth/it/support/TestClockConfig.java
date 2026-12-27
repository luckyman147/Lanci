package tn.lanci.identity.auth.it.support;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.concurrent.atomic.AtomicReference;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

/** Replaces the system clock so tests can move time (24 h, 15 min, 1 h) without sleeping. */
@TestConfiguration
public class TestClockConfig {

  @Bean
  @Primary
  public MutableClock mutableClock() {
    return new MutableClock(Instant.now());
  }

  /** A clock whose time is set by the test. */
  public static final class MutableClock extends Clock {

    private final AtomicReference<Instant> now;

    MutableClock(Instant start) {
      this.now = new AtomicReference<>(start);
    }

    public void advance(Duration duration) {
      now.updateAndGet(t -> t.plus(duration));
    }

    public void set(Instant instant) {
      now.set(instant);
    }

    @Override
    public Instant instant() {
      return now.get();
    }

    @Override
    public ZoneId getZone() {
      return ZoneOffset.UTC;
    }

    @Override
    public Clock withZone(ZoneId zone) {
      return this;
    }
  }
}

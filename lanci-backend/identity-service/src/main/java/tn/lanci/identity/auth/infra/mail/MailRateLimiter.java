package tn.lanci.identity.auth.infra.mail;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayDeque;
import java.util.Deque;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * A normal mailbox has a sending limit: at most 20 emails per minute and a daily cap kept below
 * the mailbox limit. When a limit is hit the event stays in the outbox and is retried later.
 */
@Component
public class MailRateLimiter {

  static final int PER_MINUTE = 20;

  private final Clock clock;
  private final int dailyCap;
  private final Deque<Instant> lastMinute = new ArrayDeque<>();
  private LocalDate day;
  private int sentToday;

  MailRateLimiter(Clock clock, @Value("${lanci.mail.daily-cap:300}") int dailyCap) {
    this.clock = clock;
    this.dailyCap = dailyCap;
  }

  /** @throws IllegalStateException when a limit is reached (the outbox will retry) */
  public synchronized void acquire() {
    Instant now = clock.instant();
    LocalDate today = now.atZone(ZoneOffset.UTC).toLocalDate();
    if (!today.equals(day)) {
      day = today;
      sentToday = 0;
    }
    while (!lastMinute.isEmpty() && lastMinute.peekFirst().isBefore(now.minus(Duration.ofMinutes(1)))) {
      lastMinute.removeFirst();
    }
    if (lastMinute.size() >= PER_MINUTE || sentToday >= dailyCap) {
      throw new IllegalStateException("Mail sending limit reached");
    }
    lastMinute.addLast(now);
    sentToday++;
  }
}

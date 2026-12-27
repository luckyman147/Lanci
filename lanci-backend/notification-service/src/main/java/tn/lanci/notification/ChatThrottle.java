package tn.lanci.notification;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * A conversation can be lively: the other side gets one email, then nothing for a while (the app shows the
 * rest). Kept in memory, so a restart may allow one extra email, which is harmless.
 */
@Component
class ChatThrottle {

  private final Clock clock;
  private final Duration quiet;
  private final ConcurrentHashMap<String, Instant> lastMail = new ConcurrentHashMap<>();

  ChatThrottle(Clock clock, @Value("${lanci.chat.mail-quiet-minutes:10}") long quietMinutes) {
    this.clock = clock;
    this.quiet = Duration.ofMinutes(quietMinutes);
  }

  /** True when this recipient may be emailed about this conversation now (and records it). */
  boolean allow(String applicationId, String recipient) {
    Instant now = clock.instant();
    boolean[] allowed = {false};
    lastMail.compute(applicationId + ":" + recipient, (key, last) -> {
      if (last == null || last.plus(quiet).isBefore(now)) {
        allowed[0] = true;
        return now;
      }
      return last;
    });
    if (lastMail.size() > 10_000) {
      lastMail.values().removeIf(t -> t.plus(quiet).isBefore(now));
    }
    return allowed[0];
  }
}

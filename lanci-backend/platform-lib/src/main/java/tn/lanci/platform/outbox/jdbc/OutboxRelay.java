package tn.lanci.platform.outbox.jdbc;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;
import tn.lanci.platform.outbox.EventPublisher;
import tn.lanci.platform.outbox.OutboxEvent;

/** Reads due outbox rows every 2 seconds and hands them to the EventPublisher. */
@Component
@Configuration
@EnableScheduling
public class OutboxRelay {

  private static final Logger LOG = LoggerFactory.getLogger(OutboxRelay.class);
  private static final Duration FAILED_SCRUB_AFTER = Duration.ofHours(24);

  private final JdbcOutbox store;
  private final EventPublisher publisher;
  private final TransactionTemplate tx;
  private final Clock clock;
  private final boolean enabled;
  private final int batchSize;

  public OutboxRelay(
      JdbcOutbox store,
      EventPublisher publisher,
      TransactionTemplate tx,
      Clock clock,
      @Value("${lanci.outbox.relay-enabled:true}") boolean enabled,
      @Value("${lanci.outbox.batch-size:20}") int batchSize) {
    this.store = store;
    this.publisher = publisher;
    this.tx = tx;
    this.clock = clock;
    this.enabled = enabled;
    this.batchSize = batchSize;
  }

  @Scheduled(fixedDelayString = "${lanci.outbox.poll-ms:2000}")
  public void scheduled() {
    if (!enabled) {
      return;
    }
    try {
      relayOnce();
    } catch (RuntimeException e) {
      LOG.error("Outbox relay run failed", e);
    }
  }

  /** One pass; returns how many events were attempted. Public so tests can drive it. */
  public int relayOnce() {
    Integer handled =
        tx.execute(
            status -> {
              Instant now = clock.instant();
              List<OutboxEvent> due = store.lockDue(now, batchSize);
              for (OutboxEvent event : due) {
                try {
                  publisher.deliver(event);
                  store.markSent(event.id(), clock.instant());
                } catch (Exception e) {
                  LOG.warn(
                      "Outbox delivery failed type={} id={} attempt={} error={}",
                      event.type(),
                      event.id(),
                      event.attempts() + 1,
                      e.getClass().getSimpleName());
                  store.markFailedAttempt(event, clock.instant(), e.getClass().getSimpleName());
                }
              }
              store.scrubFailedOlderThan(now.minus(FAILED_SCRUB_AFTER));
              return due.size();
            });
    return handled == null ? 0 : handled;
  }
}

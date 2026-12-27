package tn.lanci.marketplace.infra.events;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import tn.lanci.platform.outbox.EventPublisher;
import tn.lanci.platform.outbox.OutboxEvent;

/**
 * Used when no broker is configured ({@code lanci.events.transport} not {@code rabbit}). The relay is switched
 * off in that case (lanci.outbox.relay-enabled=false), so events simply wait in the outbox table until a broker
 * is set up; this class only exists so the relay has a publisher and refuses to drop anything if it is run anyway.
 */
@Component
@ConditionalOnProperty(name = "lanci.events.transport", havingValue = "none", matchIfMissing = true)
public class DisabledEventPublisher implements EventPublisher {

  @Override
  public void deliver(OutboxEvent event) {
    throw new IllegalStateException("No event transport is configured");
  }
}

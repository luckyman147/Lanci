package tn.lanci.marketplace.infra.events;

import java.time.Clock;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import tn.lanci.marketplace.app.port.MarketPorts.CompanyStandingRepository;
import tn.lanci.platform.events.DomainEvent;

/**
 * Identity tells us when a reviewer decided on a company: an approval makes the owner verified until the given
 * date, a rejection takes the standing away. A malformed event is dropped: it can never succeed.
 */
@Component
@ConditionalOnProperty(name = "lanci.events.transport", havingValue = "rabbit")
class CompanyVerificationListener {

  private static final Logger LOG = LoggerFactory.getLogger(CompanyVerificationListener.class);

  private final CompanyStandingRepository standing;
  private final Clock clock;

  CompanyVerificationListener(CompanyStandingRepository standing, Clock clock) {
    this.standing = standing;
    this.clock = clock;
  }

  @RabbitListener(queues = DomainEvent.COMPANY_VERIFICATION_QUEUE)
  @Transactional
  void onEvent(DomainEvent event) {
    Map<String, Object> data = event.data() == null ? Map.of() : event.data();
    try {
      UUID owner = UUID.fromString(String.valueOf(data.get("ownerId")));
      if ("APPROVED".equals(data.get("decision"))) {
        standing.verify(owner, Instant.parse(String.valueOf(data.get("validUntil"))), clock.instant());
      } else if ("REJECTED".equals(data.get("decision"))) {
        standing.clear(owner);
      } else {
        LOG.warn("company.verification-decided with an unknown decision, ignored");
      }
    } catch (IllegalArgumentException | DateTimeParseException e) {
      LOG.warn("company.verification-decided without a usable owner or date, ignored");
    }
  }
}

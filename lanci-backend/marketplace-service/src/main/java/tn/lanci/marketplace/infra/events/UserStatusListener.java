package tn.lanci.marketplace.infra.events;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import tn.lanci.marketplace.app.moderation.ModerationRepository;
import tn.lanci.platform.events.DomainEvent;

/**
 * Identity tells us when staff suspend or reactivate an account. A suspended business disappears from the public
 * list until it is reactivated (its data is kept). Students need nothing here: their sign-in is refused.
 */
@Component
@ConditionalOnProperty(name = "lanci.events.transport", havingValue = "rabbit")
class UserStatusListener {

  private static final Logger LOG = LoggerFactory.getLogger(UserStatusListener.class);

  private final ModerationRepository moderation;

  UserStatusListener(ModerationRepository moderation) {
    this.moderation = moderation;
  }

  @RabbitListener(queues = DomainEvent.USER_STATUS_QUEUE)
  @Transactional
  void onEvent(DomainEvent event) {
    Map<String, Object> data = event.data() == null ? Map.of() : event.data();
    Object user = data.get("userId");
    if (user == null) {
      LOG.warn("{} without a user id, ignored", event.type());
      return;
    }
    boolean business = data.get("roles") instanceof List<?> roles && roles.contains("BUSINESS");
    if (business) {
      moderation.setCompanySuspended(UUID.fromString(user.toString()), DomainEvent.USER_SUSPENDED.equals(event.type()));
    }
  }
}

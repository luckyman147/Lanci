package tn.lanci.identity.inbox;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import tn.lanci.platform.events.DomainEvent;

/**
 * Turns the business events of the marketplace into entries of the bell. The same events also feed the emails (each
 * reader has its own queue). A malformed event is dropped: it can never succeed, so retrying would only fill the failed queue.
 */
@Component
@ConditionalOnProperty(name = "lanci.mail.transport", havingValue = "rabbit")
class InboxEventListener {

  private static final Logger LOG = LoggerFactory.getLogger(InboxEventListener.class);

  private final InboxService inbox;

  InboxEventListener(InboxService inbox) {
    this.inbox = inbox;
  }

  @RabbitListener(queues = "#{T(tn.lanci.platform.events.DomainEvent).INBOX_QUEUES}")
  void onEvent(DomainEvent event) {
    Map<String, Object> d = event.data() == null ? Map.of() : event.data();
    switch (event.type()) {
      case DomainEvent.APPLICATION_RECEIVED -> add(event, d, "businessUserId", "APPLICATIONS",
          "APPLICATION_RECEIVED", null, "opportunityId", "opportunityTitle", "applicantName");
      case DomainEvent.APPLICATION_ACCEPTED -> add(event, d, "studentUserId", "APPLICATIONS",
          "APPLICATION_ACCEPTED", null, "applicationId", "opportunityTitle", "businessName");
      case DomainEvent.CHAT_MESSAGE -> add(event, d, "recipientUserId", "MESSAGES",
          "CHAT_MESSAGE", "chat:" + text(d, "applicationId"), "applicationId", "opportunityTitle", "senderName");
      case DomainEvent.JOB_DELIVERED -> job(event, d, "JOB_DELIVERED");
      case DomainEvent.JOB_CHANGES_REQUESTED -> job(event, d, "JOB_CHANGES_REQUESTED");
      case DomainEvent.JOB_COMPLETED -> job(event, d, "JOB_COMPLETED");
      case DomainEvent.OPPORTUNITY_MODERATED -> {
        String action = text(d, "action");
        if (action.equals("HIDDEN") || action.equals("REMOVED") || action.equals("RESTORED")) {
          add(event, d, "businessUserId", "MODERATION", "OPPORTUNITY_" + action, null,
              "opportunityId", "opportunityTitle");
        } else {
          LOG.warn("opportunity.moderated with an unknown action, ignored");
        }
      }
      default -> LOG.warn("Event {} has no bell entry", event.type());
    }
  }

  private void job(DomainEvent event, Map<String, Object> d, String type) {
    add(event, d, "recipientUserId", "JOBS", type, null, "applicationId", "opportunityTitle", "actorName");
  }

  /** The first key is the recipient; the others are copied as values (an empty one is left out). */
  private void add(DomainEvent event, Map<String, Object> d, String recipientKey, String category,
      String type, String collapseKey, String... keys) {
    UUID recipient;
    try {
      recipient = UUID.fromString(text(d, recipientKey));
    } catch (IllegalArgumentException e) {
      LOG.warn("{} without a usable recipient, ignored", event.type());
      return;
    }
    Map<String, Object> params = new LinkedHashMap<>();
    for (String key : keys) {
      String value = text(d, key);
      if (!value.isEmpty()) {
        params.put(key, value);
      }
    }
    inbox.add(recipient, category, type, params, collapseKey);
  }

  private static String text(Map<String, Object> data, String key) {
    Object v = data.get(key);
    return v == null ? "" : v.toString();
  }
}

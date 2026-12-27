package tn.lanci.notification;

import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import tn.lanci.platform.events.DomainEvent;
import tn.lanci.platform.mail.EmailRequest;

/**
 * opportunity.moderated: staff hid, removed or restored an opportunity. The business is told which one, what
 * happened and the reason staff gave. The reporters are never mentioned (the event does not know them).
 */
@Component
class ModerationListener {

  private static final Logger LOG = LoggerFactory.getLogger(ModerationListener.class);

  /** action in the event, then the email template that tells it. */
  private static final Map<String, String> TEMPLATES =
      Map.of("HIDDEN", "hidden", "REMOVED", "removed", "RESTORED", "restored");

  private final IdentityContacts contacts;
  private final EmailListener mailer;
  private final String webBaseUrl;

  ModerationListener(IdentityContacts contacts, EmailListener mailer, @Value("${lanci.web.base-url}") String webBaseUrl) {
    this.contacts = contacts;
    this.mailer = mailer;
    this.webBaseUrl = webBaseUrl;
  }

  @RabbitListener(queues = DomainEvent.OPPORTUNITY_MODERATED_QUEUE)
  void onEvent(DomainEvent event) throws Exception {
    String owner = text(event, "businessUserId");
    String template = TEMPLATES.get(text(event, "action"));
    if (owner.isEmpty() || template == null) {
      LOG.warn("opportunity.moderated without a recipient or a known action, ignored");
      return;
    }
    IdentityContacts.Contact contact = contacts.of(owner);
    if (contact.muted("MODERATION")) {
      return;
    }
    mailer.onRequest(new EmailRequest(contact.email(), template, contact.locale(), contact.firstName(),
        webBaseUrl + "/app/opportunities", List.of(text(event, "opportunityTitle"), text(event, "reason"))));
  }

  private static String text(DomainEvent event, String key) {
    Object value = event.data() == null ? null : event.data().get(key);
    return value == null ? "" : value.toString();
  }
}

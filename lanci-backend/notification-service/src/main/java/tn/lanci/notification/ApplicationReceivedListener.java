package tn.lanci.notification;

import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import tn.lanci.platform.events.DomainEvent;
import tn.lanci.platform.mail.EmailRequest;

/**
 * application.received: a verified student applied to an opportunity. The event holds identifiers and the
 * title, not the email of the business, so the address is asked of identity-service at this moment. If identity
 * is down the message fails, is retried with a delay, and ends in the failed queue if it never answers.
 */
@Component
class ApplicationReceivedListener {

  private static final Logger LOG = LoggerFactory.getLogger(ApplicationReceivedListener.class);

  private final IdentityContacts contacts;
  private final EmailListener mailer;
  private final String webBaseUrl;

  ApplicationReceivedListener(IdentityContacts contacts, EmailListener mailer,
      @Value("${lanci.web.base-url}") String webBaseUrl) {
    this.contacts = contacts;
    this.mailer = mailer;
    this.webBaseUrl = webBaseUrl;
  }

  @RabbitListener(queues = DomainEvent.APPLICATION_RECEIVED_QUEUE)
  void onEvent(DomainEvent event) throws Exception {
    String owner = text(event, "businessUserId");
    String opportunityId = text(event, "opportunityId");
    if (owner.isEmpty() || opportunityId.isEmpty()) {
      // a malformed event can never succeed: drop it rather than retrying it five times
      LOG.warn("application.received without a recipient or an opportunity, ignored");
      return;
    }
    IdentityContacts.Contact contact = contacts.of(owner);
    if (contact.muted("APPLICATIONS")) {
      return;
    }
    mailer.onRequest(new EmailRequest(contact.email(), "application", contact.locale(), contact.firstName(),
        webBaseUrl + "/app/opportunities/" + opportunityId + "/applicants",
        List.of(text(event, "opportunityTitle"), text(event, "applicantName"))));
  }

  private static String text(DomainEvent event, String key) {
    Object value = event.data() == null ? null : event.data().get(key);
    return value == null ? "" : value.toString();
  }
}

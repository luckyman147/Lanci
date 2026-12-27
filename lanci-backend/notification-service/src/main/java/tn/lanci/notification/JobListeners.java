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
 * job.delivered (the business is asked to confirm), job.changes-requested (the student is told) and job.completed
 * (the student is told, both sides may review). Names and a link only: the note and the delivery stay in the app.
 */
@Component
class JobListeners {

  private static final Logger LOG = LoggerFactory.getLogger(JobListeners.class);

  private final IdentityContacts contacts;
  private final EmailListener mailer;
  private final String webBaseUrl;

  JobListeners(IdentityContacts contacts, EmailListener mailer, @Value("${lanci.web.base-url}") String webBaseUrl) {
    this.contacts = contacts;
    this.mailer = mailer;
    this.webBaseUrl = webBaseUrl;
  }

  @RabbitListener(queues = DomainEvent.JOB_DELIVERED_QUEUE)
  void onDelivered(DomainEvent event) throws Exception {
    send("delivered", event);
  }

  @RabbitListener(queues = DomainEvent.JOB_CHANGES_REQUESTED_QUEUE)
  void onChangesRequested(DomainEvent event) throws Exception {
    send("changes", event);
  }

  @RabbitListener(queues = DomainEvent.JOB_COMPLETED_QUEUE)
  void onCompleted(DomainEvent event) throws Exception {
    send("completed", event);
  }

  private void send(String template, DomainEvent event) throws Exception {
    String recipient = text(event, "recipientUserId");
    String application = text(event, "applicationId");
    if (recipient.isEmpty() || application.isEmpty()) {
      // a malformed event can never succeed: drop it rather than retrying it five times
      LOG.warn("{} without a recipient or an application, ignored", event.type());
      return;
    }
    IdentityContacts.Contact contact = contacts.of(recipient);
    if (contact.muted("JOBS")) {
      return;
    }
    mailer.onRequest(new EmailRequest(contact.email(), template, contact.locale(), contact.firstName(),
        webBaseUrl + "/app/chat/" + application, List.of(text(event, "opportunityTitle"), text(event, "actorName"))));
  }

  private static String text(DomainEvent event, String key) {
    Object value = event.data() == null ? null : event.data().get(key);
    return value == null ? "" : value.toString();
  }
}

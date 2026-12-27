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
 * application.accepted (the chat opens) and chat.message (someone wrote). The events carry identifiers and
 * names, never the text of a message: the email only says who wrote and sends the reader to the app.
 */
@Component
class ChatListeners {

  private static final Logger LOG = LoggerFactory.getLogger(ChatListeners.class);

  private final IdentityContacts contacts;
  private final EmailListener mailer;
  private final ChatThrottle throttle;
  private final String webBaseUrl;

  ChatListeners(IdentityContacts contacts, EmailListener mailer, ChatThrottle throttle,
      @Value("${lanci.web.base-url}") String webBaseUrl) {
    this.contacts = contacts;
    this.mailer = mailer;
    this.throttle = throttle;
    this.webBaseUrl = webBaseUrl;
  }

  @RabbitListener(queues = DomainEvent.APPLICATION_ACCEPTED_QUEUE)
  void onAccepted(DomainEvent event) throws Exception {
    String student = text(event, "studentUserId");
    String application = text(event, "applicationId");
    if (student.isEmpty() || application.isEmpty()) {
      LOG.warn("application.accepted without a recipient or an application, ignored");
      return;
    }
    send("accepted", student, application, text(event, "opportunityTitle"), text(event, "businessName"));
  }

  @RabbitListener(queues = DomainEvent.CHAT_MESSAGE_QUEUE)
  void onMessage(DomainEvent event) throws Exception {
    String recipient = text(event, "recipientUserId");
    String application = text(event, "applicationId");
    if (recipient.isEmpty() || application.isEmpty()) {
      LOG.warn("chat.message without a recipient or an application, ignored");
      return;
    }
    if (!throttle.allow(application, recipient)) {
      return;
    }
    send("chat", recipient, application, text(event, "opportunityTitle"), text(event, "senderName"));
  }

  private void send(String template, String userId, String applicationId, String title, String name) throws Exception {
    IdentityContacts.Contact contact = contacts.of(userId);
    if (contact.muted("chat".equals(template) ? "MESSAGES" : "APPLICATIONS")) {
      return;
    }
    mailer.onRequest(new EmailRequest(contact.email(), template, contact.locale(), contact.firstName(),
        webBaseUrl + "/app/chat/" + applicationId, List.of(title, name)));
  }

  private static String text(DomainEvent event, String key) {
    Object value = event.data() == null ? null : event.data().get(key);
    return value == null ? "" : value.toString();
  }
}

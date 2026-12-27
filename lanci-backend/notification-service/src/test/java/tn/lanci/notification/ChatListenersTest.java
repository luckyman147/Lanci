package tn.lanci.notification;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import tn.lanci.platform.events.DomainEvent;
import tn.lanci.platform.mail.EmailRequest;

class ChatListenersTest {

  private final IdentityContacts contacts = mock(IdentityContacts.class);
  private final EmailListener mailer = mock(EmailListener.class);
  private final ChatThrottle throttle = new ChatThrottle(Clock.fixed(Instant.parse("2026-01-01T10:00:00Z"), ZoneOffset.UTC), 10);
  private final ChatListeners listeners = new ChatListeners(contacts, mailer, throttle, "https://app.lanci.tn");

  private static DomainEvent event(String type, Map<String, Object> data) {
    return new DomainEvent(UUID.randomUUID(), type, Instant.now(), null, data);
  }

  @Test
  void acceptingEmailsTheStudentALinkToTheChat() throws Exception {
    when(contacts.of("s1")).thenReturn(new IdentityContacts.Contact("s@x.tn", "Sara", "fr", java.util.List.of()));

    listeners.onAccepted(event(DomainEvent.APPLICATION_ACCEPTED, Map.of("studentUserId", "s1", "applicationId", "a1",
        "opportunityTitle", "Logo", "businessName", "Café Lune")));

    ArgumentCaptor<EmailRequest> sent = ArgumentCaptor.forClass(EmailRequest.class);
    verify(mailer).onRequest(sent.capture());
    org.assertj.core.api.Assertions.assertThat(sent.getValue().template()).isEqualTo("accepted");
    org.assertj.core.api.Assertions.assertThat(sent.getValue().url()).isEqualTo("https://app.lanci.tn/app/chat/a1");
  }

  @Test
  void aBusyConversationSendsOneEmailThenWaits() throws Exception {
    when(contacts.of("b1")).thenReturn(new IdentityContacts.Contact("b@x.tn", "Ali", "en", java.util.List.of()));
    DomainEvent message = event(DomainEvent.CHAT_MESSAGE, Map.of("recipientUserId", "b1", "applicationId", "a1",
        "senderName", "Sara", "opportunityTitle", "Logo"));

    listeners.onMessage(message);
    listeners.onMessage(message);
    listeners.onMessage(message);

    verify(mailer, times(1)).onRequest(any());
  }

  @Test
  void aMalformedEventIsDroppedWithoutMail() throws Exception {
    listeners.onMessage(event(DomainEvent.CHAT_MESSAGE, Map.of()));
    listeners.onAccepted(event(DomainEvent.APPLICATION_ACCEPTED, Map.of()));
    verify(mailer, never()).onRequest(any());
  }
}

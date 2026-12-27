package tn.lanci.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import tn.lanci.platform.events.DomainEvent;
import tn.lanci.platform.mail.EmailRequest;

class JobListenersTest {

  private final IdentityContacts contacts = mock(IdentityContacts.class);
  private final EmailListener mailer = mock(EmailListener.class);
  private final JobListeners listeners = new JobListeners(contacts, mailer, "https://app.lanci.tn");

  private static DomainEvent event(String type, Map<String, Object> data) {
    return new DomainEvent(UUID.randomUUID(), type, Instant.now(), null, data);
  }

  private static final Map<String, Object> DATA = Map.of("recipientUserId", "u1", "applicationId", "a1",
      "actorName", "Sara", "opportunityTitle", "Logo");

  @Test
  void eachJobEventEmailsTheRecipientALinkToTheJob() throws Exception {
    when(contacts.of("u1")).thenReturn(new IdentityContacts.Contact("u@x.tn", "Ali", "fr", java.util.List.of()));

    listeners.onDelivered(event(DomainEvent.JOB_DELIVERED, DATA));
    listeners.onChangesRequested(event(DomainEvent.JOB_CHANGES_REQUESTED, DATA));
    listeners.onCompleted(event(DomainEvent.JOB_COMPLETED, DATA));

    ArgumentCaptor<EmailRequest> sent = ArgumentCaptor.forClass(EmailRequest.class);
    verify(mailer, org.mockito.Mockito.times(3)).onRequest(sent.capture());
    assertThat(sent.getAllValues()).extracting(EmailRequest::template).containsExactly("delivered", "changes", "completed");
    assertThat(sent.getAllValues()).allSatisfy(r -> assertThat(r.url()).isEqualTo("https://app.lanci.tn/app/chat/a1"));
  }

  @Test
  void aMalformedEventIsDroppedWithoutMail() throws Exception {
    listeners.onCompleted(event(DomainEvent.JOB_COMPLETED, Map.of()));
    verify(mailer, never()).onRequest(any());
  }

  @Test
  void aPersonWhoTurnedJobEmailsOffGetsNone() throws Exception {
    when(contacts.of("u1")).thenReturn(new IdentityContacts.Contact("u@x.tn", "Ali", "fr", java.util.List.of("JOBS")));

    listeners.onDelivered(event(DomainEvent.JOB_DELIVERED, DATA));

    verify(mailer, never()).onRequest(any());
  }
}

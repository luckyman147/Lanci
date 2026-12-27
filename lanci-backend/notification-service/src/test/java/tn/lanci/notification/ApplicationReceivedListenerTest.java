package tn.lanci.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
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

class ApplicationReceivedListenerTest {

  private final IdentityContacts contacts = mock(IdentityContacts.class);
  private final EmailListener mailer = mock(EmailListener.class);
  private final ApplicationReceivedListener listener =
      new ApplicationReceivedListener(contacts, mailer, "https://app.example");

  private DomainEvent event(Map<String, Object> data) {
    return new DomainEvent(UUID.randomUUID(), DomainEvent.APPLICATION_RECEIVED, Instant.now(), "trace", data);
  }

  @Test
  void emailsTheBusinessInItsLanguageWithALinkToTheApplicants() throws Exception {
    when(contacts.of("owner-1")).thenReturn(new IdentityContacts.Contact("biz@example.com", "Karim", "en", java.util.List.of()));

    listener.onEvent(event(Map.of("businessUserId", "owner-1", "opportunityId", "op-9",
        "opportunityTitle", "Logo design", "applicantName", "Sara B.")));

    ArgumentCaptor<EmailRequest> sent = ArgumentCaptor.forClass(EmailRequest.class);
    verify(mailer).onRequest(sent.capture());
    assertThat(sent.getValue().to()).isEqualTo("biz@example.com");
    assertThat(sent.getValue().template()).isEqualTo("application");
    assertThat(sent.getValue().locale()).isEqualTo("en");
    assertThat(sent.getValue().url()).isEqualTo("https://app.example/app/opportunities/op-9/applicants");
    assertThat(sent.getValue().details()).containsExactly("Logo design", "Sara B.");
  }

  @Test
  void anEventWithoutRecipientIsDroppedNotRetried() throws Exception {
    listener.onEvent(event(Map.of("opportunityId", "op-9")));

    verify(mailer, never()).onRequest(any());
  }

  @Test
  void whenIdentityFailsTheMessageFailsSoRabbitMqRetries() {
    when(contacts.of("owner-1")).thenThrow(new IllegalStateException("down"));

    assertThatThrownBy(() -> listener.onEvent(event(Map.of("businessUserId", "owner-1", "opportunityId", "op-9"))))
        .isInstanceOf(IllegalStateException.class);
  }

  @Test
  void theApplicationMailReadsWellInEveryLanguage() {
    var renderer = new EmailTemplateRenderer();
    for (String lang : new String[] {"fr", "en", "ar"}) {
      var mail = renderer.render("application", lang, "Karim", "https://x/y",
          java.util.List.of("Logo design", "Sara B."));
      assertThat(mail.subject()).contains("Logo design");
      assertThat(mail.html()).contains("Sara B.").doesNotContain("{0}", "{1}", "{{");
    }
  }
}

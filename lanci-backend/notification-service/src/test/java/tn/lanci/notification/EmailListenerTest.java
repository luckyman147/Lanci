package tn.lanci.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Properties;
import org.junit.jupiter.api.Test;
import org.springframework.mail.javamail.JavaMailSender;
import tn.lanci.platform.mail.EmailRequest;

class EmailListenerTest {

  private final Clock clock = Clock.fixed(Instant.parse("2026-01-01T10:00:00Z"), ZoneOffset.UTC);
  private final JavaMailSender sender = mock(JavaMailSender.class);

  private EmailListener listener(int dailyCap) {
    when(sender.createMimeMessage()).thenReturn(new MimeMessage(Session.getInstance(new Properties())));
    return new EmailListener(sender, new EmailTemplateRenderer(), new MailRateLimiter(clock, dailyCap),
        "sender@example.com", "LANCI");
  }

  @Test
  void sendsTheRenderedMailInTheLanguageOfTheUser() throws Exception {
    EmailListener listener = listener(10);

    listener.onRequest(new EmailRequest("student@example.com", "confirm", "en", "Sara",
        "https://app.example/confirm-email?token=abc"));

    var sent = org.mockito.ArgumentCaptor.forClass(MimeMessage.class);
    verify(sender).send(sent.capture());
    MimeMessage message = sent.getValue();
    assertThat(message.getAllRecipients()[0].toString()).isEqualTo("student@example.com");
    assertThat(message.getSubject()).isEqualTo("Confirm your LANCI email address");
    assertThat(message.getFrom()[0].toString()).contains("sender@example.com");
  }

  @Test
  void theLogoIsAttachedInlineSoTheHtmlCanShowIt() throws Exception {
    listener(10).onRequest(new EmailRequest("a@example.com", "confirm", "fr", "A", "https://app.example/x"));

    var sent = org.mockito.ArgumentCaptor.forClass(MimeMessage.class);
    verify(sender).send(sent.capture());
    java.io.ByteArrayOutputStream raw = new java.io.ByteArrayOutputStream();
    sent.getValue().writeTo(raw);
    String mime = raw.toString(java.nio.charset.StandardCharsets.ISO_8859_1);
    assertThat(mime).contains("Content-ID: <lanci-logo>").contains("Content-Type: image/png").contains("multipart/related");
  }

  @Test
  void refusesWhenTheDailyCapIsReachedSoRabbitMqRetriesLater() throws Exception {
    EmailListener listener = listener(1);
    var request = new EmailRequest("a@example.com", "reset", "fr", "A", "https://app.example/x");
    listener.onRequest(request);

    assertThatThrownBy(() -> listener.onRequest(request)).isInstanceOf(IllegalStateException.class);
    verify(sender, org.mockito.Mockito.times(1)).send(any(MimeMessage.class));
  }

  @Test
  void anUnknownTemplateFailsAndSendsNothing() {
    EmailListener listener = listener(10);

    assertThatThrownBy(() -> listener.onRequest(new EmailRequest("a@example.com", "nope", "fr", "A", "u")))
        .isInstanceOf(RuntimeException.class);
    verify(sender, never()).send(any(MimeMessage.class));
  }
}

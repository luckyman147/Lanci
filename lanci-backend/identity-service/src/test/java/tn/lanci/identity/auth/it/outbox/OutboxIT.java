package tn.lanci.identity.auth.it.outbox;

import static org.assertj.core.api.Assertions.assertThat;
import static tn.lanci.identity.auth.it.support.Sessions.PASSWORD;

import jakarta.mail.Multipart;
import jakarta.mail.Part;
import jakarta.mail.internet.MimeMessage;
import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import tn.lanci.identity.auth.it.support.IntegrationTestBase;
import tn.lanci.platform.outbox.jdbc.OutboxRelay;

/** The outbox delivers emails reliably, in the user's language, and never keeps a raw token. */
class OutboxIT extends IntegrationTestBase {

  @Autowired OutboxRelay relay;

  @BeforeEach
  void drainOlderEvents() {
    for (int i = 0; i < 50 && relay.relayOnce() > 0; i++) {
      // earlier tests queued events; send them so this test only sees its own
    }
  }

  private List<MimeMessage> mailTo(String email) throws Exception {
    return Arrays.stream(MAIL.getReceivedMessages()).filter(m -> {
      try {
        return m.getAllRecipients()[0].toString().equals(email);
      } catch (Exception e) {
        return false;
      }
    }).toList();
  }

  private static String text(Part part) throws Exception {
    Object content = part.getContent();
    if (content instanceof Multipart multi) {
      StringBuilder all = new StringBuilder();
      for (int i = 0; i < multi.getCount(); i++) {
        all.append(text(multi.getBodyPart(i)));
      }
      return all.toString();
    }
    return String.valueOf(content);
  }

  private void registerIn(String email, String locale) throws Exception {
    sessions.post("/api/v1/auth/register", null, null, Map.of("firstName", "Yosri", "lastName", "Ben Salah",
        "email", email, "password", PASSWORD, "role", "STUDENT", "locale", locale, "termsAccepted", true));
  }

  @Test
  void theConfirmationEmailIsSentWithTheLinkAndTheSecretIsRemoved() throws Exception {
    String email = sessions.uniqueEmail();
    registerIn(email, "fr");
    String token = sessions.outboxToken(email, "user.registered");

    relay.relayOnce();

    List<MimeMessage> mails = mailTo(email);
    assertThat(mails).hasSize(1);
    assertThat(mails.get(0).getSubject()).isEqualTo("Confirmez votre adresse email LANCI");
    assertThat(text(mails.get(0))).contains("/confirm-email?token=" + token).contains("Bonjour Yosri,");
    assertThat(jdbc.queryForObject("SELECT status FROM outbox_events WHERE payload->'data'->>'email' = ?",
        String.class, email)).isEqualTo("SENT");
    assertThat(jdbc.queryForObject("SELECT payload->'secrets' IS NULL FROM outbox_events"
        + " WHERE payload->'data'->>'email' = ?", Boolean.class, email)).isTrue();
  }

  @Test
  void anArabicEmailIsRightToLeftAndKeepsItsLetters() throws Exception {
    String email = sessions.uniqueEmail();
    registerIn(email, "ar");

    relay.relayOnce();

    MimeMessage mail = mailTo(email).get(0);
    assertThat(mail.getSubject()).isEqualTo("أكّد بريدك الإلكتروني في LANCI");
    assertThat(text(mail)).contains("dir=\"rtl\"").contains("تأكيد بريدي الإلكتروني");
  }

  @Test
  void noSentRowKeepsARawToken() throws Exception {
    registerIn(sessions.uniqueEmail(), "en");
    relay.relayOnce();

    assertThat(jdbc.queryForObject(
        "SELECT count(*) FROM outbox_events WHERE status = 'SENT' AND payload->'secrets' IS NOT NULL",
        Integer.class)).isZero();
  }

  @Test
  void aDownMailServerIsRetriedWithBackoffThenMarkedFailedAndScrubbed() throws Exception {
    String email = sessions.uniqueEmail();
    registerIn(email, "fr");
    MAIL.stop();
    try {
      relay.relayOnce();
      assertThat(attempts(email)).isEqualTo(1);
      relay.relayOnce(); // not due yet: the first retry waits 2 seconds
      assertThat(attempts(email)).isEqualTo(1);
      for (long seconds : new long[] {3, 11, 61, 601}) {
        clock.advance(Duration.ofSeconds(seconds));
        relay.relayOnce();
      }
      assertThat(status(email)).isEqualTo("FAILED");
      clock.advance(Duration.ofHours(25));
      relay.relayOnce();
      assertThat(jdbc.queryForObject("SELECT payload->'secrets' IS NULL FROM outbox_events"
          + " WHERE payload->'data'->>'email' = ?", Boolean.class, email)).isTrue();
    } finally {
      MAIL.start();
    }
  }

  private int attempts(String email) {
    return jdbc.queryForObject("SELECT attempts FROM outbox_events WHERE payload->'data'->>'email' = ?",
        Integer.class, email);
  }

  private String status(String email) {
    return jdbc.queryForObject("SELECT status FROM outbox_events WHERE payload->'data'->>'email' = ?",
        String.class, email);
  }
}

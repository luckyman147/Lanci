package tn.lanci.notification;

import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/** Asks identity-service where to write to a user. Only the id of the user travels; nothing is kept here. */
@Component
class IdentityContacts {

  /** What identity answers. */
  record Contact(String email, String firstName, String locale, java.util.List<String> muted) {

    /** True when the person turned this kind of email off (APPLICATIONS, MESSAGES, JOBS, MODERATION). */
    boolean muted(String category) {
      return muted != null && muted.contains(category);
    }
  }

  private final RestClient identity;
  private final String token;

  IdentityContacts(@Value("${lanci.identity.base-url}") String baseUrl,
      @Value("${lanci.identity.internal-token:}") String token) {
    SimpleClientHttpRequestFactory timeouts = new SimpleClientHttpRequestFactory();
    timeouts.setConnectTimeout(Duration.ofSeconds(3));
    timeouts.setReadTimeout(Duration.ofSeconds(5));
    this.identity = RestClient.builder().baseUrl(baseUrl).requestFactory(timeouts).build();
    this.token = token;
  }

  /** @throws IllegalStateException when identity does not answer with an address (the message is retried) */
  Contact of(String userId) {
    Contact contact = identity.get().uri("/api/v1/internal/users/{id}/contact", userId)
        .header("X-Internal-Token", token).retrieve().body(Contact.class);
    if (contact == null || contact.email() == null || contact.email().isBlank()) {
      throw new IllegalStateException("Identity returned no address");
    }
    return contact;
  }
}

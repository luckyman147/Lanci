package tn.lanci.platform.mail;

/**
 * The one message any service sends to ask for an email. notification-service renders it in the
 * user's language and sends it. {@code template} is a key such as confirm, reset, invite, approved
 * or rejected; {@code url} is the link of the button (it may carry a one-time token). {@code details} are
 * optional values the template puts into its subject and text as {0}, {1}, and so on.
 */
public record EmailRequest(String to, String template, String locale, String firstName, String url,
    java.util.List<String> details) {

  /** A request without extra values (confirm, reset, invite and the like). */
  public EmailRequest(String to, String template, String locale, String firstName, String url) {
    this(to, template, locale, firstName, url, java.util.List.of());
  }

  /** Topic exchange all services publish to. */
  public static final String EXCHANGE = "lanci.email";

  /** Queue notification-service reads. */
  public static final String QUEUE = "lanci.email.send";

  public static final String ROUTING_KEY = "email.send";

  /** Messages that still fail after the retries land here, for a person to look at. */
  public static final String DEAD_EXCHANGE = "lanci.email.dead";

  public static final String DEAD_QUEUE = "lanci.email.failed";
}

package tn.lanci.marketplace.app.limit;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Requests per minute, per signed-in user (or per address when nobody is signed in). Settings
 * {@code lanci.marketplace.rate-limit.*}. The gateway in front has its own limits; these protect the
 * service itself and give the apps a clear 429 with how long to wait.
 */
@ConfigurationProperties(prefix = "lanci.marketplace.rate-limit")
public record RateLimitProperties(
    /** Reading and searching the public list. */
    Integer browse,
    /** Reading one opportunity. */
    Integer detail,
    /** Applying (a student sending messages to businesses). */
    Integer apply,
    /** A business posting, editing, pausing, closing or deleting. */
    Integer write) {

  public RateLimitProperties {
    if (browse == null) browse = 60;
    if (detail == null) detail = 120;
    if (apply == null) apply = 10;
    if (write == null) write = 20;
  }
}

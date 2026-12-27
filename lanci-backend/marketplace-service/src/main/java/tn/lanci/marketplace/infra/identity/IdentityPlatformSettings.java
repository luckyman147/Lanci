package tn.lanci.marketplace.infra.identity;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import tn.lanci.marketplace.app.settings.PlatformSettings;
import tn.lanci.marketplace.infra.config.MarketProperties;

/**
 * Reads the settings staff chose from identity-service, at most once a minute. If identity does not answer, the
 * last known values are kept (or the defaults), and it is asked again only after 15 seconds: a settings page being
 * down must never slow down or break chat and reviews.
 */
@Component
public class IdentityPlatformSettings implements PlatformSettings {

  private static final Logger LOG = LoggerFactory.getLogger(IdentityPlatformSettings.class);
  private static final Duration FRESH = Duration.ofSeconds(60);
  private static final Duration RETRY = Duration.ofSeconds(15);

  private final RestClient identity;
  private final String token;
  private final Clock clock;
  private volatile Map<String, Integer> values = Map.of();
  private volatile Instant nextLookup = Instant.MIN;

  IdentityPlatformSettings(RestClient identityClient, MarketProperties props, Clock clock) {
    this.identity = identityClient;
    this.token = props.internalToken();
    this.clock = clock;
  }

  @Override
  public int chatMaxPerMinute() {
    return value("chat.maxPerMinute", DEFAULT_CHAT_MAX_PER_MINUTE);
  }

  @Override
  public int reviewsPublicAfterDays() {
    return value("reviews.publicAfterDays", DEFAULT_REVIEWS_PUBLIC_AFTER_DAYS);
  }

  private int value(String key, int fallback) {
    refreshIfDue();
    Integer v = values.get(key);
    return v == null || v < 1 ? fallback : v;
  }

  private void refreshIfDue() {
    Instant now = clock.instant();
    if (now.isBefore(nextLookup)) {
      return;
    }
    synchronized (this) {
      if (now.isBefore(nextLookup)) {
        return;
      }
      try {
        Map<String, Integer> fresh = identity.get().uri("/api/v1/internal/settings")
            .header("X-Internal-Token", token).retrieve().body(new ParameterizedTypeReference<>() {});
        values = fresh == null ? Map.of() : Map.copyOf(fresh);
        nextLookup = now.plus(FRESH);
      } catch (RuntimeException e) {
        LOG.warn("Settings not available from identity-service, using the last known values");
        nextLookup = now.plus(RETRY);
      }
    }
  }
}

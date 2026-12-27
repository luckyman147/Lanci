package tn.lanci.identity.auth.domain.session;

import java.time.Duration;
import java.util.Optional;

/** Lifetimes of tokens and sessions (architecture v1.3, sections 4.1 and 4.3). */
public final class SessionPolicy {

  private SessionPolicy() {}

  public static final Duration ACCESS_TTL = Duration.ofMinutes(15);
  public static final Duration ENROLMENT_TOKEN_TTL = Duration.ofMinutes(10);
  /** A refresh token rotated this recently is answered with an access token only (no family revoke). */
  public static final Duration ROTATION_GRACE = Duration.ofSeconds(10);

  /** A team member's session is short whichever front end they use (web or back office): 30 minutes idle, 8 hours at most. */
  public static Duration refreshTtl(ClientApp app, boolean team) {
    return refreshTtl(team ? ClientApp.BACKOFFICE : app);
  }

  public static Optional<Duration> familyCap(ClientApp app, boolean team) {
    return familyCap(team ? ClientApp.BACKOFFICE : app);
  }

  public static Duration refreshTtl(ClientApp app) {
    return switch (app) {
      case WEB -> Duration.ofDays(7);
      case MOBILE -> Duration.ofDays(30);
      case BACKOFFICE -> Duration.ofMinutes(30);
    };
  }

  /** Back office sessions end 8 hours after sign-in whatever the activity. */
  public static Optional<Duration> familyCap(ClientApp app) {
    return app == ClientApp.BACKOFFICE ? Optional.of(Duration.ofHours(8)) : Optional.empty();
  }
}

package tn.lanci.identity.auth.app.port;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;
import tn.lanci.identity.auth.domain.preferences.NotificationCategory;

/** Persistence port of the email preferences. */
public final class PreferencePorts {

  private PreferencePorts() {}

  public interface MutedRepository {
    Set<NotificationCategory> mutedBy(UUID userId);

    void setMuted(UUID userId, NotificationCategory category, boolean muted, Instant now);
  }
}

package tn.lanci.identity.auth.app.preferences;

import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.lanci.identity.auth.app.port.PreferencePorts.MutedRepository;
import tn.lanci.identity.auth.app.port.SecondFactorPorts.Setting;
import tn.lanci.identity.auth.app.port.SecondFactorPorts.SettingRepository;
import tn.lanci.identity.auth.app.port.UserRepository;
import tn.lanci.identity.auth.domain.error.AuthError;
import tn.lanci.identity.auth.domain.error.AuthException;
import tn.lanci.identity.auth.domain.preferences.NotificationCategory;
import tn.lanci.identity.auth.domain.user.User;

/**
 * Account settings that are not the profile: which emails a person receives, a summary of what the platform
 * keeps about their account, and a download of that data.
 */
@Service
@Transactional
public class AccountPreferences {

  /** One switch of the notifications screen. */
  public record Item(NotificationCategory category, boolean enabled) {}

  public record NotificationsView(List<Item> categories) {}

  /** What the privacy screen shows: when the terms were accepted and what the account holds. */
  public record PrivacyView(String termsVersion, Instant termsAcceptedAt, Instant memberSince, Instant emailVerifiedAt,
      boolean secondFactorEnabled) {}

  private final UserRepository users;
  private final MutedRepository muted;
  private final SettingRepository secondFactor;
  private final Clock clock;

  AccountPreferences(UserRepository users, MutedRepository muted, SettingRepository secondFactor, Clock clock) {
    this.users = users;
    this.muted = muted;
    this.secondFactor = secondFactor;
    this.clock = clock;
  }

  @Transactional(readOnly = true)
  public NotificationsView notifications(UUID userId) {
    return view(muted.mutedBy(userId));
  }

  public NotificationsView setNotification(UUID userId, NotificationCategory category, boolean enabled) {
    user(userId);
    muted.setMuted(userId, category, !enabled, clock.instant());
    return view(muted.mutedBy(userId));
  }

  /** For notification-service and the mail sender: the kinds this person turned off. */
  @Transactional(readOnly = true)
  public Set<NotificationCategory> mutedOf(UUID userId) {
    return muted.mutedBy(userId);
  }

  @Transactional(readOnly = true)
  public PrivacyView privacy(UUID userId) {
    User user = user(userId);
    return new PrivacyView(user.terms() == null ? null : user.terms().version(),
        user.terms() == null ? null : user.terms().acceptedAt(), user.createdAt(), user.emailVerifiedAt(),
        secondFactor.find(userId).map(Setting::enabled).orElse(false));
  }

  /** Everything this module holds about the account, readable by the person. No password hash, no secrets. */
  @Transactional(readOnly = true)
  public Map<String, Object> export(UUID userId) {
    User user = user(userId);
    Map<String, Object> out = new LinkedHashMap<>();
    out.put("exportedAt", clock.instant());
    out.put("account", Map.of("id", user.id(), "email", user.email().value(), "status", user.status().name(),
        "roles", user.roles().stream().map(Enum::name).sorted().toList(), "createdAt", user.createdAt()));
    out.put("profile", Map.of("firstName", user.profile().firstName(), "lastName", user.profile().lastName(),
        "displayName", user.profile().displayName(), "locale", user.profile().locale()));
    Map<String, Object> terms = new LinkedHashMap<>();
    terms.put("version", user.terms() == null ? null : user.terms().version());
    terms.put("acceptedAt", user.terms() == null ? null : user.terms().acceptedAt());
    out.put("terms", terms);
    out.put("emailVerifiedAt", user.emailVerifiedAt());
    out.put("secondFactorEnabled", secondFactor.find(userId).map(Setting::enabled).orElse(false));
    out.put("emailPreferences", view(muted.mutedBy(userId)).categories().stream()
        .collect(LinkedHashMap::new, (m, i) -> m.put(i.category().name(), i.enabled()), Map::putAll));
    return out;
  }

  private static NotificationsView view(Set<NotificationCategory> off) {
    return new NotificationsView(java.util.Arrays.stream(NotificationCategory.values())
        .map(c -> new Item(c, !off.contains(c))).toList());
  }

  private User user(UUID userId) {
    return users.findById(userId).orElseThrow(() -> new AuthException(AuthError.NOT_FOUND, "Unknown account"));
  }
}

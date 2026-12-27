package tn.lanci.identity.auth.domain.user.profile;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import tn.lanci.identity.auth.domain.error.AuthError;
import tn.lanci.identity.auth.domain.error.AuthException;

/**
 * What identity-service knows about the person. An entity inside the User aggregate (composition,
 * 1:1, same primary key): created with the user, saved in the same transaction, reachable only
 * through {@link User#profile()}.
 */
public final class Profile {

  public static final Set<String> LOCALES = Set.of("fr", "en", "ar");
  private static final int MAX_NAME = 80;

  private final UUID userId;
  private String firstName;
  private String lastName;
  private String displayName;
  private String locale;
  private UUID avatarId;
  private final Instant createdAt;
  private Instant updatedAt;

  private Profile(
      UUID userId,
      String firstName,
      String lastName,
      String displayName,
      String locale,
      UUID avatarId,
      Instant createdAt,
      Instant updatedAt) {
    this.userId = userId;
    this.avatarId = avatarId;
    this.firstName = firstName;
    this.lastName = lastName;
    this.displayName = displayName;
    this.locale = locale;
    this.createdAt = createdAt;
    this.updatedAt = updatedAt;
  }

  public static Profile create(
      UUID userId, String firstName, String lastName, String locale, Instant now) {
    String first = cleanName("firstName", firstName);
    String last = cleanName("lastName", lastName);
    return new Profile(userId, first, last, defaultDisplayName(first, last), cleanLocale(locale), null, now, now);
  }

  /** Rebuilds a stored profile (persistence only). */
  public static Profile restore(
      UUID userId,
      String firstName,
      String lastName,
      String displayName,
      String locale,
      UUID avatarId,
      Instant createdAt,
      Instant updatedAt) {
    return new Profile(userId, firstName, lastName, displayName, locale, avatarId, createdAt, updatedAt);
  }

  public void rename(String first, String last, Instant now) {
    this.firstName = cleanName("firstName", first);
    this.lastName = cleanName("lastName", last);
    this.updatedAt = now;
  }

  public void changeDisplayName(String name, Instant now) {
    String cleaned = cleanName("displayName", name);
    this.displayName = cleaned;
    this.updatedAt = now;
  }

  public void changeLocale(String newLocale, Instant now) {
    this.locale = cleanLocale(newLocale);
    this.updatedAt = now;
  }

  /** The picture of the person: null removes it. Only the id lives here; the image is stored apart. */
  public void changeAvatar(UUID newAvatarId, Instant now) {
    this.avatarId = newAvatarId;
    this.updatedAt = now;
  }

  public String fullName() {
    return firstName + " " + lastName;
  }

  static String defaultDisplayName(String first, String last) {
    return first + " " + last.substring(0, 1).toUpperCase() + ".";
  }

  private static String cleanName(String field, String raw) {
    String value = raw == null ? "" : raw.trim().replaceAll("\\s+", " ");
    if (value.isEmpty() || value.length() > MAX_NAME) {
      throw new AuthException(
          AuthError.VALIDATION_FAILED,
          field + " is invalid",
          java.util.Map.of(),
          List.of(new AuthException.FieldIssue(field, "INVALID")));
    }
    return value;
  }

  private static String cleanLocale(String raw) {
    String value = raw == null ? "" : raw.trim().toLowerCase();
    if (!LOCALES.contains(value)) {
      throw new AuthException(
          AuthError.VALIDATION_FAILED,
          "locale is invalid",
          java.util.Map.of(),
          List.of(new AuthException.FieldIssue("locale", "INVALID")));
    }
    return value;
  }

  public UUID userId() {
    return userId;
  }

  public String firstName() {
    return firstName;
  }

  public String lastName() {
    return lastName;
  }

  public String displayName() {
    return displayName;
  }

  public String locale() {
    return locale;
  }

  public UUID avatarId() {
    return avatarId;
  }

  public Instant createdAt() {
    return createdAt;
  }

  public Instant updatedAt() {
    return updatedAt;
  }
}

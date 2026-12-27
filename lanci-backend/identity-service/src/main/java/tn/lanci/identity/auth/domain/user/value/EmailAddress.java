package tn.lanci.identity.auth.domain.user.value;

import java.util.Locale;
import java.util.regex.Pattern;
import tn.lanci.identity.auth.domain.error.AuthError;
import tn.lanci.identity.auth.domain.error.AuthException;

/** Normalised (trimmed, lower-case) email address. */
public record EmailAddress(String value) {

  private static final Pattern SHAPE =
      Pattern.compile("^[A-Za-z0-9._%+'-]{1,64}@[A-Za-z0-9](?:[A-Za-z0-9-]*[A-Za-z0-9])?(?:\\.[A-Za-z0-9](?:[A-Za-z0-9-]*[A-Za-z0-9])?)+$");

  public EmailAddress {
    if (value == null) {
      throw new AuthException(AuthError.INVALID_EMAIL, "Email is required");
    }
  }

  public static EmailAddress of(String raw) {
    if (raw == null) {
      throw new AuthException(AuthError.INVALID_EMAIL, "Email is required");
    }
    String normalised = raw.trim().toLowerCase(Locale.ROOT);
    if (normalised.length() > 254 || !SHAPE.matcher(normalised).matches()) {
      throw new AuthException(AuthError.INVALID_EMAIL, "Email address is not valid");
    }
    return new EmailAddress(normalised);
  }

  public String localPart() {
    return value.substring(0, value.indexOf('@'));
  }
}

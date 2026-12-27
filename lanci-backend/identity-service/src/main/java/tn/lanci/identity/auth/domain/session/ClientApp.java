package tn.lanci.identity.auth.domain.session;

import java.util.Locale;
import tn.lanci.identity.auth.domain.error.AuthError;
import tn.lanci.identity.auth.domain.error.AuthException;

/** Which front end is asking (header X-LANCI-App). A hint for session policy, not a security boundary. */
public enum ClientApp {
  WEB,
  BACKOFFICE,
  MOBILE;

  public static ClientApp parse(String header) {
    if (header == null) {
      throw new AuthException(AuthError.VALIDATION_FAILED, "Header X-LANCI-App is required");
    }
    try {
      return valueOf(header.trim().toUpperCase(Locale.ROOT));
    } catch (IllegalArgumentException e) {
      throw new AuthException(AuthError.VALIDATION_FAILED, "Unknown X-LANCI-App value");
    }
  }

  public boolean isBackOffice() {
    return this == BACKOFFICE;
  }
}

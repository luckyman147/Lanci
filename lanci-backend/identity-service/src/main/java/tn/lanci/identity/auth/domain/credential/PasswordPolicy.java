package tn.lanci.identity.auth.domain.credential;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Predicate;
import tn.lanci.identity.auth.domain.error.AuthError;
import tn.lanci.identity.auth.domain.error.AuthException;
import tn.lanci.identity.auth.domain.user.value.EmailAddress;

/** Minimum 10 characters, not a common password, not the email (story A-01). */
public record PasswordPolicy(int minLength, int maxLength) {

  public static final PasswordPolicy DEFAULT = new PasswordPolicy(10, 128);

  /** @return issue codes (empty when the password is acceptable) */
  public List<String> validate(String raw, EmailAddress email, Predicate<String> isCommon) {
    List<String> issues = new ArrayList<>();
    if (raw == null || raw.length() < minLength) {
      issues.add("TOO_SHORT");
      return issues;
    }
    if (raw.length() > maxLength) {
      issues.add("TOO_LONG");
    }
    String lower = raw.toLowerCase(Locale.ROOT);
    if (isCommon.test(lower)) {
      issues.add("COMMON");
    }
    if (email != null && lower.contains(email.localPart()) && email.localPart().length() >= 4) {
      issues.add("CONTAINS_EMAIL");
    }
    return issues;
  }

  public void require(String raw, EmailAddress email, Predicate<String> isCommon) {
    List<String> issues = validate(raw, email, isCommon);
    if (!issues.isEmpty()) {
      throw new AuthException(
          AuthError.WEAK_PASSWORD,
          "Password does not meet the rules",
          java.util.Map.of("reasons", issues),
          List.of(new AuthException.FieldIssue("password", issues.get(0))));
    }
  }
}

package tn.lanci.identity.auth.domain.user;

import java.time.Instant;
import java.util.EnumSet;
import java.util.Set;
import java.util.UUID;
import tn.lanci.identity.auth.domain.error.AuthError;
import tn.lanci.identity.auth.domain.error.AuthException;
import tn.lanci.identity.auth.domain.role.Role;
import tn.lanci.identity.auth.domain.role.RoleConflictPolicy;
import tn.lanci.identity.auth.domain.user.profile.Profile;
import tn.lanci.identity.auth.domain.user.value.EmailAddress;
import tn.lanci.identity.auth.domain.user.value.TermsConsent;
import tn.lanci.identity.auth.domain.user.value.UserStatus;

/** The three ways a {@link User} comes to exist: sign-up, staff invitation, and loading from storage. */
public final class UserFactory {

  private UserFactory() {}

  /** Self-service sign-up (A-01): STUDENT or BUSINESS only; waits for email confirmation. */
  public static User register(UUID id, EmailAddress email, String firstName, String lastName,
      String locale, String passwordHash, Role role, TermsConsent terms, Instant now) {
    if (!role.isSelfService()) {
      throw new AuthException(AuthError.ROLE_NOT_ALLOWED, "This role cannot be chosen at sign-up");
    }
    if (terms == null || terms.version() == null || terms.version().isBlank()) {
      throw new AuthException(AuthError.TERMS_NOT_ACCEPTED, "The terms must be accepted");
    }
    Profile profile = Profile.create(id, firstName, lastName, locale, now);
    return new User(id, email, profile, passwordHash, UserStatus.PENDING_EMAIL, EnumSet.of(role),
        0, null, 0, null, terms, now);
  }

  /** Staff account created by invitation: no password until the invite link is used. */
  public static User inviteStaff(UUID id, EmailAddress email, String firstName, String lastName,
      String locale, Set<Role> roles, RoleConflictPolicy conflicts, Instant now) {
    if (roles.isEmpty() || roles.stream().anyMatch(Role::isSelfService)) {
      throw new AuthException(AuthError.ROLE_CONFLICT, "A team account needs staff roles only");
    }
    conflicts.check(roles);
    Profile profile = Profile.create(id, firstName, lastName, locale, now);
    return new User(id, email, profile, null, UserStatus.PENDING_EMAIL, roles,
        0, null, 0, null, null, now);
  }

  /** Rebuilds a stored user (persistence only). */
  public static User restore(UUID id, EmailAddress email, Profile profile, String passwordHash,
      UserStatus status, Set<Role> roles, long authzVersion, Instant emailVerifiedAt,
      int failedAttempts, Instant lockedUntil, TermsConsent terms, Instant createdAt) {
    return new User(id, email, profile, passwordHash, status, roles, authzVersion, emailVerifiedAt,
        failedAttempts, lockedUntil, terms, createdAt);
  }
}

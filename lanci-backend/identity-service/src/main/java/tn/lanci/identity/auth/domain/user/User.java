package tn.lanci.identity.auth.domain.user;

import java.time.Instant;
import java.util.Collections;
import java.util.EnumSet;
import java.util.Set;
import java.util.UUID;
import tn.lanci.identity.auth.domain.error.AuthError;
import tn.lanci.identity.auth.domain.error.AuthException;
import tn.lanci.identity.auth.domain.role.Role;
import tn.lanci.identity.auth.domain.role.RoleConflictPolicy;
import tn.lanci.identity.auth.domain.session.ClientApp;
import tn.lanci.identity.auth.domain.user.profile.Profile;
import tn.lanci.identity.auth.domain.user.value.EmailAddress;
import tn.lanci.identity.auth.domain.user.value.TermsConsent;
import tn.lanci.identity.auth.domain.user.value.UserStatus;

/**
 * Aggregate root of the auth module. Owns its {@link Profile} (composition) and its role set;
 * tokens, overrides and TOTP secrets reference the user by id only. Created through {@link
 * UserFactory}.
 */
public final class User {

  private final UUID id;
  private final EmailAddress email;
  private final Profile profile;
  private String passwordHash;
  private UserStatus status;
  private final Set<Role> roles;
  private long authzVersion;
  private Instant emailVerifiedAt;
  private int failedAttempts;
  private Instant lockedUntil;
  private final TermsConsent terms;
  private final Instant createdAt;

  User(UUID id, EmailAddress email, Profile profile, String passwordHash, UserStatus status,
      Set<Role> roles, long authzVersion, Instant emailVerifiedAt, int failedAttempts,
      Instant lockedUntil, TermsConsent terms, Instant createdAt) {
    this.id = id;
    this.email = email;
    this.profile = profile;
    this.passwordHash = passwordHash;
    this.status = status;
    this.roles = roles.isEmpty() ? EnumSet.noneOf(Role.class) : EnumSet.copyOf(roles);
    this.authzVersion = authzVersion;
    this.emailVerifiedAt = emailVerifiedAt;
    this.failedAttempts = failedAttempts;
    this.lockedUntil = lockedUntil;
    this.terms = terms;
    this.createdAt = createdAt;
  }

  public void confirmEmail(Instant now) {
    if (status == UserStatus.PENDING_EMAIL) {
      status = UserStatus.ACTIVE;
      emailVerifiedAt = now;
    }
  }

  public boolean isLocked(Instant now) {
    return status == UserStatus.LOCKED && lockedUntil != null && now.isBefore(lockedUntil);
  }

  /** A lock whose time has passed no longer applies; call before checking the password. */
  public void clearExpiredLock(Instant now) {
    if (status == UserStatus.LOCKED && !isLocked(now)) {
      unlock();
    }
  }

  public void recordSuccess() {
    unlock();
  }

  /** Clears the failure counter and any lock (success, or a password reset by the owner). */
  public void unlock() {
    failedAttempts = 0;
    lockedUntil = null;
    if (status == UserStatus.LOCKED) {
      status = emailVerifiedAt == null ? UserStatus.PENDING_EMAIL : UserStatus.ACTIVE;
    }
  }

  public boolean requiresMfa() {
    return roles.stream().anyMatch(Role::isStaff);
  }

  /**
   * Team members use the back office or the web app (always with their authenticator code, and with the short
   * session of the team); students and businesses use web and mobile, never the back office.
   */
  public boolean canUse(ClientApp app) {
    return requiresMfa() ? app != ClientApp.MOBILE : !app.isBackOffice();
  }

  public void setRoles(Set<Role> newRoles, RoleConflictPolicy conflicts) {
    if (newRoles.isEmpty()) {
      throw new AuthException(AuthError.ROLE_CONFLICT, "An account needs at least one role");
    }
    conflicts.check(newRoles);
    if (requiresMfa() != newRoles.stream().anyMatch(Role::isStaff)) {
      throw new AuthException(
          AuthError.ROLE_CONFLICT, "A student or business account cannot become a team account");
    }
    roles.clear();
    roles.addAll(newRoles);
    authzVersion++;
  }

  public void changePassword(String newHash) {
    this.passwordHash = newHash;
  }

  public void suspend() {
    this.status = UserStatus.SUSPENDED;
    authzVersion++;
  }

  public void reactivate() {
    if (status == UserStatus.SUSPENDED) {
      this.status = emailVerifiedAt == null ? UserStatus.PENDING_EMAIL : UserStatus.ACTIVE;
      authzVersion++;
    }
  }

  public void bumpAuthzVersion() {
    authzVersion++;
  }

  public UUID id() { return id; }
  public EmailAddress email() { return email; }
  public Profile profile() { return profile; }
  public String passwordHash() { return passwordHash; }
  public UserStatus status() { return status; }
  public Set<Role> roles() { return Collections.unmodifiableSet(roles); }
  public long authzVersion() { return authzVersion; }
  public Instant emailVerifiedAt() { return emailVerifiedAt; }
  public int failedAttempts() { return failedAttempts; }
  public Instant lockedUntil() { return lockedUntil; }
  public TermsConsent terms() { return terms; }
  public Instant createdAt() { return createdAt; }
}

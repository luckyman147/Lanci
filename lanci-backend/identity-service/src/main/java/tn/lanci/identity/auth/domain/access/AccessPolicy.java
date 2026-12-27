package tn.lanci.identity.auth.domain.access;

import java.time.Duration;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import tn.lanci.identity.auth.domain.access.override.OverrideEffect;
import tn.lanci.identity.auth.domain.access.override.PermissionOverride;
import tn.lanci.identity.auth.domain.access.permission.EffectivePermissions;
import tn.lanci.identity.auth.domain.access.permission.RoleCatalog;
import tn.lanci.identity.auth.domain.error.AuthError;
import tn.lanci.identity.auth.domain.error.AuthException;
import tn.lanci.identity.auth.domain.role.Role;
import tn.lanci.identity.auth.domain.role.RoleConflictPolicy;
import tn.lanci.identity.auth.domain.user.User;
import tn.lanci.identity.auth.domain.user.value.UserStatus;

/** Pure rules of the access model: effective permissions and the anti-escalation guard rails. */
public final class AccessPolicy {

  public static final Duration MAX_GRANT = Duration.ofDays(30);

  private final RoleConflictPolicy conflicts;

  public AccessPolicy(RoleConflictPolicy conflicts) {
    this.conflicts = conflicts;
  }

  /** (role permissions + active GRANTs) - active DENYs; nothing unless the account is ACTIVE. */
  public EffectivePermissions effectivePermissions(
      User user, RoleCatalog catalog, List<PermissionOverride> overrides, Instant now) {
    if (user.status() != UserStatus.ACTIVE) {
      return EffectivePermissions.NONE;
    }
    Set<String> codes = new HashSet<>(catalog.permissionsOf(user.roles()));
    for (PermissionOverride o : overrides) {
      if (o.isActive(now)
          && o.effect() == OverrideEffect.GRANT
          && !catalog.isSealed(o.permissionCode())
          && catalog.find(o.permissionCode()).isPresent()) {
        codes.add(o.permissionCode());
      }
    }
    for (PermissionOverride o : overrides) {
      if (o.isActive(now) && o.effect() == OverrideEffect.DENY) {
        codes.remove(o.permissionCode());
      }
    }
    return new EffectivePermissions(codes);
  }

  /**
   * @param otherSuperAdmins how many OTHER active accounts hold SUPER_ADMIN
   */
  public void assertCanChangeRoles(User actor, User target, Set<Role> newRoles, long otherSuperAdmins) {
    if (actor.id().equals(target.id())) {
      throw new AuthException(AuthError.ESCALATION_DENIED, "You cannot change your own access");
    }
    conflicts.check(newRoles);
    boolean losesSuperAdmin =
        target.roles().contains(Role.SUPER_ADMIN) && !newRoles.contains(Role.SUPER_ADMIN);
    if (losesSuperAdmin && otherSuperAdmins == 0) {
      throw new AuthException(
          AuthError.LAST_SUPER_ADMIN, "The last super-admin cannot lose this role");
    }
  }

  public void assertCanSuspend(User actor, User target, long otherSuperAdmins) {
    if (actor.id().equals(target.id())) {
      throw new AuthException(AuthError.ESCALATION_DENIED, "You cannot change your own access");
    }
    if (target.roles().contains(Role.SUPER_ADMIN) && otherSuperAdmins == 0) {
      throw new AuthException(AuthError.LAST_SUPER_ADMIN, "The last super-admin cannot be suspended");
    }
  }

  public void assertCanOverride(
      User actor,
      User target,
      String code,
      OverrideEffect effect,
      String reason,
      Instant expiresAt,
      EffectivePermissions actorPermissions,
      RoleCatalog catalog,
      Instant now) {
    if (actor.id().equals(target.id())) {
      throw new AuthException(AuthError.ESCALATION_DENIED, "You cannot change your own access");
    }
    if (catalog.find(code).isEmpty()) {
      throw new AuthException(AuthError.VALIDATION_FAILED, "Unknown permission", Map.of("permission", code));
    }
    if (reason == null || reason.isBlank()) {
      throw new AuthException(
          AuthError.VALIDATION_FAILED,
          "A reason is required",
          Map.of(),
          List.of(new AuthException.FieldIssue("reason", "REQUIRED")));
    }
    if (effect == OverrideEffect.GRANT) {
      if (catalog.isSealed(code)) {
        throw new AuthException(
            AuthError.SEALED_PERMISSION, "This permission can only come from a role", Map.of("permission", code));
      }
      if (!actorPermissions.has(code)) {
        throw new AuthException(
            AuthError.ESCALATION_DENIED, "You cannot grant a permission you do not hold", Map.of("permission", code));
      }
      if (expiresAt == null || !expiresAt.isAfter(now) || expiresAt.isAfter(now.plus(MAX_GRANT))) {
        throw new AuthException(
            AuthError.VALIDATION_FAILED,
            "A grant must expire within 30 days",
            Map.of(),
            List.of(new AuthException.FieldIssue("expiresAt", "INVALID")));
      }
    }
  }
}

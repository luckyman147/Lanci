package tn.lanci.identity.auth.domain.role;

import java.util.Map;
import java.util.Set;
import tn.lanci.identity.auth.domain.error.AuthError;
import tn.lanci.identity.auth.domain.error.AuthException;

/**
 * Static separation of duties.
 *
 * <ul>
 *   <li>STUDENT and BUSINESS exclude every other role (and each other).
 *   <li>REVIEWER excludes SUPPORT, ADMIN and SUPER_ADMIN: the PRD says a reviewer who is also an
 *       admin must use two accounts, so document access stays narrow.
 * </ul>
 */
public final class RoleConflictPolicy {

  public static final RoleConflictPolicy DEFAULT = new RoleConflictPolicy();

  private RoleConflictPolicy() {}

  public boolean conflictsWith(Role a, Role b) {
    if (a == b) {
      return false;
    }
    if (a.isSelfService() || b.isSelfService()) {
      return true;
    }
    return (a == Role.REVIEWER) != (b == Role.REVIEWER);
  }

  public void check(Set<Role> roles) {
    for (Role a : roles) {
      for (Role b : roles) {
        if (a.ordinal() < b.ordinal() && conflictsWith(a, b)) {
          throw new AuthException(
              AuthError.ROLE_CONFLICT,
              "These roles cannot be held by the same account",
              Map.of("roles", Set.of(a.name(), b.name())));
        }
      }
    }
  }
}

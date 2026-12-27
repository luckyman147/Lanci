package tn.lanci.identity.auth.domain.access;

import static tn.lanci.identity.auth.testsupport.TestData.T0;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import tn.lanci.identity.auth.domain.access.override.OverrideEffect;
import tn.lanci.identity.auth.domain.access.override.PermissionOverride;
import tn.lanci.identity.auth.domain.access.permission.Permission;
import tn.lanci.identity.auth.domain.access.permission.RoleCatalog;
import tn.lanci.identity.auth.domain.role.Role;
import tn.lanci.identity.auth.domain.user.User;

/** A small catalog and override builder shared by the access tests. */
final class AccessFixtures {

  private AccessFixtures() {}

  static RoleCatalog catalog() {
    return new RoleCatalog(
        List.of(
            new Permission("user:read", "", false, false, false),
            new Permission("user:suspend", "", true, false, false),
            new Permission("identity:document:open", "", true, true, false)),
        Map.of(
            Role.REVIEWER, Set.of("user:read", "identity:document:open"),
            Role.SUPPORT, Set.of("user:read", "user:suspend"),
            Role.SUPER_ADMIN, Set.of("user:read", "user:suspend")));
  }

  static PermissionOverride override(User user, String code, OverrideEffect effect, Instant expires) {
    return new PermissionOverride(UUID.randomUUID(), user.id(), code, effect, "because",
        UUID.randomUUID(), T0, expires, null);
  }
}

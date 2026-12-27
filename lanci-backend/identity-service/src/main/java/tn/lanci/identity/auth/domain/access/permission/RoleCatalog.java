package tn.lanci.identity.auth.domain.access.permission;

import java.util.Collection;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import tn.lanci.identity.auth.domain.role.Role;

/**
 * Read-only role to permission map. It is loaded from tables written only by a reviewed Flyway
 * migration; there is no role hierarchy, every role lists its permissions explicitly.
 */
public final class RoleCatalog {

  private final Map<String, Permission> permissions;
  private final Map<Role, Set<String>> byRole;

  public RoleCatalog(Collection<Permission> permissions, Map<Role, Set<String>> byRole) {
    Map<String, Permission> p = new HashMap<>();
    permissions.forEach(x -> p.put(x.code(), x));
    this.permissions = Map.copyOf(p);
    Map<Role, Set<String>> copy = new EnumMap<>(Role.class);
    byRole.forEach((role, codes) -> copy.put(role, Set.copyOf(codes)));
    this.byRole = copy;
  }

  public Set<String> permissionsOf(Role role) {
    return byRole.getOrDefault(role, Set.of());
  }

  public Set<String> permissionsOf(Set<Role> roles) {
    Set<String> all = new HashSet<>();
    roles.forEach(r -> all.addAll(permissionsOf(r)));
    return all;
  }

  public Optional<Permission> find(String code) {
    return Optional.ofNullable(permissions.get(code));
  }

  public boolean isSealed(String code) {
    return find(code).map(Permission::sealed).orElse(false);
  }

  public boolean isSensitive(String code) {
    return find(code).map(Permission::sensitive).orElse(false);
  }

  public Collection<Permission> all() {
    return permissions.values();
  }

  public Map<Role, Set<String>> byRole() {
    return byRole;
  }
}

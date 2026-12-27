package tn.lanci.identity.auth.app.access.overrides;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.lanci.identity.auth.app.AuthModels.PermissionInfo;
import tn.lanci.identity.auth.app.AuthModels.RolesView;
import tn.lanci.identity.auth.app.access.support.ActorGuard;
import tn.lanci.identity.auth.app.port.AccessPorts.RoleCatalogRepository;
import tn.lanci.identity.auth.domain.access.permission.Permission;
import tn.lanci.identity.auth.domain.access.permission.RoleCatalog;
import tn.lanci.identity.auth.domain.role.Role;
import tn.lanci.platform.security.permission.Permissions;

/** Read-only view of the role to permission map, for the team-management screens. */
@Service
@Transactional(readOnly = true)
public class CatalogQueries {

  private final ActorGuard guard;
  private final RoleCatalogRepository catalog;

  CatalogQueries(ActorGuard guard, RoleCatalogRepository catalog) {
    this.guard = guard;
    this.catalog = catalog;
  }

  public RolesView roles(UUID actorId) {
    guard.require(actorId, Permissions.TEAM_MANAGE);
    RoleCatalog loaded = catalog.load();
    Map<String, List<String>> byRole = new TreeMap<>();
    for (Role role : Role.values()) {
      byRole.put(role.name(), loaded.permissionsOf(role).stream().sorted().toList());
    }
    return new RolesView(byRole.keySet().stream().toList(), byRole);
  }

  public List<PermissionInfo> permissions(UUID actorId) {
    guard.require(actorId, Permissions.TEAM_MANAGE);
    return catalog.load().all().stream()
        .sorted(Comparator.comparing(Permission::code))
        .map(p -> new PermissionInfo(p.code(), p.description(), p.sensitive(), p.sealed(), p.ownScope()))
        .toList();
  }
}

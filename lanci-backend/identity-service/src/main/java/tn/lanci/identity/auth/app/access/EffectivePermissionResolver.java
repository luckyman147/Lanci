package tn.lanci.identity.auth.app.access;

import java.time.Clock;
import org.springframework.stereotype.Component;
import tn.lanci.identity.auth.app.port.AccessPorts.OverrideRepository;
import tn.lanci.identity.auth.app.port.AccessPorts.RoleCatalogRepository;
import tn.lanci.identity.auth.domain.access.AccessPolicy;
import tn.lanci.identity.auth.domain.access.permission.EffectivePermissions;
import tn.lanci.identity.auth.domain.user.User;

/** Computes what a user may do right now (roles + active grants - active denies). */
@Component
public class EffectivePermissionResolver {

  private final RoleCatalogRepository catalog;
  private final OverrideRepository overrides;
  private final AccessPolicy policy;
  private final Clock clock;

  public EffectivePermissionResolver(
      RoleCatalogRepository catalog, OverrideRepository overrides, AccessPolicy policy, Clock clock) {
    this.catalog = catalog;
    this.overrides = overrides;
    this.policy = policy;
    this.clock = clock;
  }

  public EffectivePermissions resolve(User user) {
    return policy.effectivePermissions(user, catalog.load(), overrides.findByUser(user.id()), clock.instant());
  }
}

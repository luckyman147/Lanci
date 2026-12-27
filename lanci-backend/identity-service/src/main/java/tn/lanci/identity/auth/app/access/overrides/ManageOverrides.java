package tn.lanci.identity.auth.app.access.overrides;

import java.time.Clock;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.lanci.identity.auth.app.AuthModels.OverrideCommand;
import tn.lanci.identity.auth.app.access.support.AccessChangeRecorder;
import tn.lanci.identity.auth.app.access.support.ActorGuard;
import tn.lanci.identity.auth.app.access.support.ActorGuard.Actor;
import tn.lanci.identity.auth.app.port.AccessPorts.OverrideRepository;
import tn.lanci.identity.auth.app.port.AccessPorts.RoleCatalogRepository;
import tn.lanci.identity.auth.app.port.UserRepository;
import tn.lanci.identity.auth.domain.access.AccessPolicy;
import tn.lanci.identity.auth.domain.access.audit.AuthzAction;
import tn.lanci.identity.auth.domain.access.override.OverrideEffect;
import tn.lanci.identity.auth.domain.access.override.PermissionOverride;
import tn.lanci.identity.auth.domain.error.AuthError;
import tn.lanci.identity.auth.domain.error.AuthException;
import tn.lanci.identity.auth.domain.user.User;
import tn.lanci.platform.security.permission.Permissions;

/** Time-boxed grants and denies of single permissions (access:override, super-admin only). */
@Service
@Transactional
public class ManageOverrides {

  private final ActorGuard guard;
  private final AccessPolicy policy;
  private final RoleCatalogRepository catalog;
  private final OverrideRepository overrides;
  private final UserRepository users;
  private final AccessChangeRecorder recorder;
  private final Clock clock;

  ManageOverrides(ActorGuard guard, AccessPolicy policy, RoleCatalogRepository catalog,
      OverrideRepository overrides, UserRepository users, AccessChangeRecorder recorder, Clock clock) {
    this.guard = guard;
    this.policy = policy;
    this.catalog = catalog;
    this.overrides = overrides;
    this.users = users;
    this.recorder = recorder;
    this.clock = clock;
  }

  public UUID apply(UUID actorId, UUID targetId, OverrideCommand cmd) {
    Instant now = clock.instant();
    Actor actor = guard.requireWithPermissions(actorId, Permissions.ACCESS_OVERRIDE);
    User target = guard.target(targetId);
    policy.assertCanOverride(actor.actor(), target, cmd.permission(), cmd.effect(), cmd.reason(),
        cmd.expiresAt(), actor.permissions(), catalog.load(), now);

    PermissionOverride created = new PermissionOverride(UUID.randomUUID(), targetId, cmd.permission(),
        cmd.effect(), cmd.reason(), actorId, now, cmd.expiresAt(), null);
    overrides.save(created);
    changed(actor.actor(), target,
        cmd.effect() == OverrideEffect.GRANT ? AuthzAction.OVERRIDE_GRANTED : AuthzAction.OVERRIDE_DENIED,
        detail(cmd.permission(), cmd.reason(), cmd.expiresAt()));
    return created.id();
  }

  public void revoke(UUID actorId, UUID targetId, UUID overrideId) {
    Actor actor = guard.requireWithPermissions(actorId, Permissions.ACCESS_OVERRIDE);
    User target = guard.target(targetId);
    PermissionOverride existing = overrides.findById(overrideId)
        .filter(o -> o.userId().equals(targetId))
        .orElseThrow(() -> new AuthException(AuthError.NOT_FOUND, "Unknown override"));
    existing.revoke(clock.instant());
    overrides.save(existing);
    changed(actor.actor(), target, AuthzAction.OVERRIDE_REVOKED,
        detail(existing.permissionCode(), existing.reason(), existing.expiresAt()));
  }

  private void changed(User actor, User target, AuthzAction action, Map<String, Object> detail) {
    target.bumpAuthzVersion();
    users.save(target);
    recorder.record(actor, target, action, detail);
    recorder.endSessions(target);
  }

  private static Map<String, Object> detail(String permission, String reason, Instant expiresAt) {
    Map<String, Object> detail = new HashMap<>();
    detail.put("permission", permission);
    detail.put("reason", reason);
    if (expiresAt != null) {
      detail.put("expiresAt", expiresAt.toString());
    }
    return detail;
  }
}

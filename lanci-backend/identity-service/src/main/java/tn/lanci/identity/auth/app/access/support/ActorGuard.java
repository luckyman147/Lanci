package tn.lanci.identity.auth.app.access.support;

import java.util.UUID;
import org.springframework.stereotype.Component;
import tn.lanci.identity.auth.app.access.EffectivePermissionResolver;
import tn.lanci.identity.auth.app.port.UserRepository;
import tn.lanci.identity.auth.domain.access.permission.EffectivePermissions;
import tn.lanci.identity.auth.domain.error.AuthError;
import tn.lanci.identity.auth.domain.error.AuthException;
import tn.lanci.identity.auth.domain.user.User;

/** Loads the acting user and checks their LIVE permission in the database, not the token's copy. */
@Component
public class ActorGuard {

  private final UserRepository users;
  private final EffectivePermissionResolver resolver;

  ActorGuard(UserRepository users, EffectivePermissionResolver resolver) {
    this.users = users;
    this.resolver = resolver;
  }

  public User require(UUID actorId, String permission) {
    return requireWithPermissions(actorId, permission).actor();
  }

  public Actor requireWithPermissions(UUID actorId, String permission) {
    User actor = users.findById(actorId)
        .orElseThrow(() -> new AuthException(AuthError.FORBIDDEN, "Not allowed"));
    EffectivePermissions perms = resolver.resolve(actor);
    if (!perms.has(permission)) {
      throw new AuthException(AuthError.FORBIDDEN, "You are not allowed to do this");
    }
    return new Actor(actor, perms);
  }

  public User target(UUID targetId) {
    return users.findById(targetId)
        .orElseThrow(() -> new AuthException(AuthError.NOT_FOUND, "Unknown account"));
  }

  /** The acting user together with what they may do right now. */
  public record Actor(User actor, EffectivePermissions permissions) {}
}

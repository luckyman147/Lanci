package tn.lanci.identity.auth.app.access.staff;

import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.lanci.identity.auth.app.access.support.AccessChangeRecorder;
import tn.lanci.identity.auth.app.access.support.ActorGuard;
import tn.lanci.identity.auth.app.port.UserRepository;
import tn.lanci.identity.auth.domain.access.AccessPolicy;
import tn.lanci.identity.auth.domain.access.audit.AuthzAction;
import tn.lanci.identity.auth.domain.error.AuthError;
import tn.lanci.identity.auth.domain.error.AuthException;
import tn.lanci.identity.auth.domain.role.Role;
import tn.lanci.identity.auth.domain.user.User;
import tn.lanci.identity.auth.domain.user.value.UserStatus;
import tn.lanci.platform.outbox.Outbox;
import tn.lanci.platform.security.permission.Permissions;

/**
 * Suspends or reactivates an account (BO-03). Suspending ends every session, refuses the next sign-in, tells the
 * person by email and tells the marketplace (a suspended business disappears from the public list). Reason is
 * mandatory and kept in the activity log.
 */
@Service
@Transactional
public class SuspendUser {

  private final ActorGuard guard;
  private final UserRepository users;
  private final AccessPolicy policy;
  private final AccessChangeRecorder recorder;
  private final Outbox outbox;

  SuspendUser(ActorGuard guard, UserRepository users, AccessPolicy policy, AccessChangeRecorder recorder,
      Outbox outbox) {
    this.guard = guard;
    this.users = users;
    this.policy = policy;
    this.recorder = recorder;
    this.outbox = outbox;
  }

  public void suspend(UUID actorId, UUID targetId, String reason) {
    User actor = guard.require(actorId, Permissions.USER_SUSPEND);
    User target = guard.target(targetId);
    long otherSuperAdmins = users.countOtherActiveWithRole(Role.SUPER_ADMIN, targetId);
    policy.assertCanSuspend(actor, target, otherSuperAdmins);
    if (target.status() == UserStatus.SUSPENDED) {
      throw new AuthException(AuthError.ROLE_CONFLICT, "This account is already suspended");
    }
    target.suspend();
    users.save(target);
    recorder.record(actor, target, AuthzAction.USER_SUSPENDED, Map.of("reason", reason));
    recorder.endSessions(target);
    announce("user.suspended", target, reason);
  }

  public void reactivate(UUID actorId, UUID targetId, String reason) {
    User actor = guard.require(actorId, Permissions.USER_SUSPEND);
    User target = guard.target(targetId);
    if (actor.id().equals(target.id())) {
      throw new AuthException(AuthError.ESCALATION_DENIED, "You cannot change your own access");
    }
    if (target.status() != UserStatus.SUSPENDED) {
      throw new AuthException(AuthError.ROLE_CONFLICT, "This account is not suspended");
    }
    target.reactivate();
    users.save(target);
    recorder.record(actor, target, AuthzAction.USER_REACTIVATED, Map.of("reason", reason));
    announce("user.reactivated", target, reason);
  }

  private void announce(String type, User target, String reason) {
    outbox.append(type, Map.of("userId", target.id().toString(), "email", target.email().value(),
        "firstName", target.profile().firstName(), "locale", target.profile().locale(),
        "roles", target.roles().stream().map(Role::name).sorted().toList(), "reason", reason), null);
  }
}

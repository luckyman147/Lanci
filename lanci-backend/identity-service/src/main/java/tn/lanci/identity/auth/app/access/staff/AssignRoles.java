package tn.lanci.identity.auth.app.access.staff;

import java.util.EnumSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.lanci.identity.auth.app.access.support.AccessChangeRecorder;
import tn.lanci.identity.auth.app.access.support.ActorGuard;
import tn.lanci.identity.auth.app.port.UserRepository;
import tn.lanci.identity.auth.domain.access.AccessPolicy;
import tn.lanci.identity.auth.domain.access.audit.AuthzAction;
import tn.lanci.identity.auth.domain.role.Role;
import tn.lanci.identity.auth.domain.role.RoleConflictPolicy;
import tn.lanci.identity.auth.domain.user.User;
import tn.lanci.platform.security.permission.Permissions;

/** Replaces a team member's roles under the guard rails of {@link AccessPolicy}. */
@Service
@Transactional
public class AssignRoles {

  private final ActorGuard guard;
  private final UserRepository users;
  private final AccessPolicy policy;
  private final RoleConflictPolicy conflicts;
  private final AccessChangeRecorder recorder;

  AssignRoles(ActorGuard guard, UserRepository users, AccessPolicy policy,
      RoleConflictPolicy conflicts, AccessChangeRecorder recorder) {
    this.guard = guard;
    this.users = users;
    this.policy = policy;
    this.conflicts = conflicts;
    this.recorder = recorder;
  }

  public void execute(UUID actorId, UUID targetId, Set<Role> newRoles) {
    User actor = guard.require(actorId, Permissions.TEAM_MANAGE);
    User target = guard.target(targetId);
    long otherSuperAdmins = users.countOtherActiveWithRole(Role.SUPER_ADMIN, targetId);
    policy.assertCanChangeRoles(actor, target, newRoles, otherSuperAdmins);

    Set<Role> before = EnumSet.copyOf(target.roles());
    target.setRoles(newRoles, conflicts);
    users.save(target);
    for (Role added : newRoles) {
      if (!before.contains(added)) {
        recorder.record(actor, target, AuthzAction.ROLE_ASSIGNED, Map.of("role", added.name()));
      }
    }
    for (Role removed : before) {
      if (!newRoles.contains(removed)) {
        recorder.record(actor, target, AuthzAction.ROLE_REMOVED, Map.of("role", removed.name()));
      }
    }
    recorder.endSessions(target);
  }
}

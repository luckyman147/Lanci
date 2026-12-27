package tn.lanci.identity.auth.app.access;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import tn.lanci.identity.auth.app.AuthModels.CreateStaffCommand;
import tn.lanci.identity.auth.app.AuthModels.OverrideCommand;
import tn.lanci.identity.auth.app.AuthModels.PermissionInfo;
import tn.lanci.identity.auth.app.AuthModels.RolesView;
import tn.lanci.identity.auth.app.AuthModels.UserView;
import tn.lanci.identity.auth.domain.role.Role;

/**
 * Team accounts, role assignment and permission overrides. Every method re-reads the actor's live
 * permissions from the database (never trusts the token alone) and writes an audit row.
 */
public interface AccessFacade {

  UserView createStaffAccount(UUID actorId, CreateStaffCommand cmd);

  void assignRoles(UUID actorId, UUID targetUserId, Set<Role> roles);

  /** @return the id of the new override */
  UUID applyOverride(UUID actorId, UUID targetUserId, OverrideCommand cmd);

  void revokeOverride(UUID actorId, UUID targetUserId, UUID overrideId);

  /** Ends the account's sessions and refuses its next sign-in; the reason is mandatory and logged. */
  void suspendUser(UUID actorId, UUID targetUserId, String reason);

  void reactivateUser(UUID actorId, UUID targetUserId, String reason);

  RolesView listRoles(UUID actorId);

  List<PermissionInfo> listPermissions(UUID actorId);
}

package tn.lanci.identity.auth.app.access;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import tn.lanci.identity.auth.app.AuthModels.CreateStaffCommand;
import tn.lanci.identity.auth.app.AuthModels.OverrideCommand;
import tn.lanci.identity.auth.app.AuthModels.PermissionInfo;
import tn.lanci.identity.auth.app.AuthModels.RolesView;
import tn.lanci.identity.auth.app.AuthModels.UserView;
import tn.lanci.identity.auth.app.access.overrides.CatalogQueries;
import tn.lanci.identity.auth.app.access.overrides.ManageOverrides;
import tn.lanci.identity.auth.app.access.staff.AssignRoles;
import tn.lanci.identity.auth.app.access.staff.CreateStaffAccount;
import tn.lanci.identity.auth.app.access.staff.SuspendUser;
import tn.lanci.identity.auth.domain.role.Role;

/** Delegates each access operation to its use case. */
@Service
public class AccessApplicationService implements AccessFacade {

  private final CreateStaffAccount createStaff;
  private final AssignRoles assignRoles;
  private final ManageOverrides overrides;
  private final CatalogQueries catalog;
  private final SuspendUser suspension;

  AccessApplicationService(CreateStaffAccount createStaff, AssignRoles assignRoles,
      ManageOverrides overrides, CatalogQueries catalog, SuspendUser suspension) {
    this.createStaff = createStaff;
    this.assignRoles = assignRoles;
    this.overrides = overrides;
    this.catalog = catalog;
    this.suspension = suspension;
  }

  @Override
  public UserView createStaffAccount(UUID actorId, CreateStaffCommand cmd) {
    return createStaff.execute(actorId, cmd);
  }

  @Override
  public void assignRoles(UUID actorId, UUID targetUserId, Set<Role> roles) {
    assignRoles.execute(actorId, targetUserId, roles);
  }

  @Override
  public UUID applyOverride(UUID actorId, UUID targetUserId, OverrideCommand cmd) {
    return overrides.apply(actorId, targetUserId, cmd);
  }

  @Override
  public void revokeOverride(UUID actorId, UUID targetUserId, UUID overrideId) {
    overrides.revoke(actorId, targetUserId, overrideId);
  }

  @Override
  public void suspendUser(UUID actorId, UUID targetUserId, String reason) {
    suspension.suspend(actorId, targetUserId, reason);
  }

  @Override
  public void reactivateUser(UUID actorId, UUID targetUserId, String reason) {
    suspension.reactivate(actorId, targetUserId, reason);
  }

  @Override
  public RolesView listRoles(UUID actorId) {
    return catalog.roles(actorId);
  }

  @Override
  public List<PermissionInfo> listPermissions(UUID actorId) {
    return catalog.permissions(actorId);
  }
}

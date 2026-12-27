package tn.lanci.identity.auth.api.access;

import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import tn.lanci.identity.auth.api.dto.AuthRequests.AssignRolesRequest;
import tn.lanci.identity.auth.api.dto.AuthRequests.CreateStaffRequest;
import tn.lanci.identity.auth.api.dto.AuthRequests.OverrideRequest;
import tn.lanci.identity.auth.api.dto.AuthResponses.OverrideCreated;
import tn.lanci.identity.auth.app.AuthModels.CreateStaffCommand;
import tn.lanci.identity.auth.app.AuthModels.OverrideCommand;
import tn.lanci.identity.auth.app.AuthModels.PermissionInfo;
import tn.lanci.identity.auth.app.AuthModels.RolesView;
import tn.lanci.identity.auth.app.AuthModels.UserView;
import tn.lanci.identity.auth.app.access.AccessFacade;
import tn.lanci.platform.security.permission.Permissions;
import tn.lanci.platform.security.permission.RequiresPermission;

/** Team accounts, roles and permission overrides (BO-05, partly pulled forward). */
@RestController
@RequestMapping("/api/v1/admin/access")
public class AccessAdminController {

  private final AccessFacade access;

  AccessAdminController(AccessFacade access) {
    this.access = access;
  }

  @GetMapping("/roles")
  @RequiresPermission(Permissions.TEAM_MANAGE)
  public RolesView roles(@AuthenticationPrincipal Jwt jwt) {
    return access.listRoles(actor(jwt));
  }

  @GetMapping("/permissions")
  @RequiresPermission(Permissions.TEAM_MANAGE)
  public List<PermissionInfo> permissions(@AuthenticationPrincipal Jwt jwt) {
    return access.listPermissions(actor(jwt));
  }

  @PostMapping("/users")
  @ResponseStatus(HttpStatus.CREATED)
  @RequiresPermission(Permissions.TEAM_MANAGE)
  public UserView createStaff(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody CreateStaffRequest r) {
    return access.createStaffAccount(actor(jwt),
        new CreateStaffCommand(r.email(), r.firstName(), r.lastName(), r.locale(), r.roles()));
  }

  @PutMapping("/users/{id}/roles")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  @RequiresPermission(Permissions.TEAM_MANAGE)
  public void assignRoles(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
      @Valid @RequestBody AssignRolesRequest r) {
    access.assignRoles(actor(jwt), id, r.roles());
  }

  @PostMapping("/users/{id}/overrides")
  @ResponseStatus(HttpStatus.CREATED)
  @RequiresPermission(Permissions.ACCESS_OVERRIDE)
  public OverrideCreated applyOverride(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
      @Valid @RequestBody OverrideRequest r) {
    return new OverrideCreated(access.applyOverride(actor(jwt), id,
        new OverrideCommand(r.permission(), r.effect(), r.reason(), r.expiresAt())));
  }

  @DeleteMapping("/users/{id}/overrides/{overrideId}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  @RequiresPermission(Permissions.ACCESS_OVERRIDE)
  public void revokeOverride(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
      @PathVariable UUID overrideId) {
    access.revokeOverride(actor(jwt), id, overrideId);
  }

  private static UUID actor(Jwt jwt) {
    return UUID.fromString(jwt.getSubject());
  }
}

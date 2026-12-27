package tn.lanci.identity.admin;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import tn.lanci.identity.admin.AdminQueries.Stats;
import tn.lanci.identity.admin.AdminQueries.UserDetail;
import tn.lanci.identity.admin.AdminQueries.UserPage;
import tn.lanci.identity.auth.app.access.AccessFacade;
import tn.lanci.identity.auth.domain.error.AuthError;
import tn.lanci.identity.auth.domain.error.AuthException;
import tn.lanci.platform.security.permission.Permissions;
import tn.lanci.platform.security.permission.RequiresPermission;

/** BO-03 and the dashboard counters: find a person, see their status, suspend or reactivate them. */
@RestController
@RequestMapping("/api/v1/admin")
public class AdminUsersController {

  record ReasonRequest(@NotBlank @Size(max = 500) String reason) {}

  private static final int MAX_PAGE = 100;

  private final AdminQueries queries;
  private final AccessFacade access;

  AdminUsersController(AdminQueries queries, AccessFacade access) {
    this.queries = queries;
    this.access = access;
  }

  @GetMapping("/users")
  @RequiresPermission(Permissions.USER_READ)
  public UserPage users(@RequestParam(required = false) String q, @RequestParam(required = false) String role,
      @RequestParam(required = false) String status, @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "20") int size) {
    return queries.users(q, role, status, Math.max(page, 0), Math.min(Math.max(size, 1), MAX_PAGE));
  }

  @GetMapping("/users/{id}")
  @RequiresPermission(Permissions.USER_READ)
  public UserDetail user(@PathVariable UUID id) {
    return queries.user(id).orElseThrow(() -> new AuthException(AuthError.NOT_FOUND, "Unknown account"));
  }

  @PostMapping("/users/{id}/suspend")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  @RequiresPermission(Permissions.USER_SUSPEND)
  public void suspend(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @Valid @RequestBody ReasonRequest r) {
    access.suspendUser(UUID.fromString(jwt.getSubject()), id, r.reason().trim());
  }

  @PostMapping("/users/{id}/reactivate")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  @RequiresPermission(Permissions.USER_SUSPEND)
  public void reactivate(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
      @Valid @RequestBody ReasonRequest r) {
    access.reactivateUser(UUID.fromString(jwt.getSubject()), id, r.reason().trim());
  }

  @GetMapping("/stats")
  @RequiresPermission(Permissions.USER_READ)
  public Stats stats() {
    return queries.stats();
  }
}

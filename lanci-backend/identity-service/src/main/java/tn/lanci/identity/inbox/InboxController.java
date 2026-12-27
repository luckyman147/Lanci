package tn.lanci.identity.inbox;

import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import tn.lanci.identity.inbox.InboxService.InboxView;
import tn.lanci.platform.security.permission.Permissions;
import tn.lanci.platform.security.permission.RequiresPermission;

/** The bell of the signed-in person: what happened, how many are new, and marking them read. */
@RestController
@RequestMapping("/api/v1/auth/me/inbox")
public class InboxController {

  public record Unread(int unread) {}

  private final InboxService inbox;

  InboxController(InboxService inbox) {
    this.inbox = inbox;
  }

  @GetMapping
  @RequiresPermission(Permissions.PROFILE_OWN_READ)
  public InboxView list(@AuthenticationPrincipal Jwt jwt, @RequestParam(defaultValue = "20") int limit) {
    return inbox.view(id(jwt), limit);
  }

  @GetMapping("/unread-count")
  @RequiresPermission(Permissions.PROFILE_OWN_READ)
  public Unread unread(@AuthenticationPrincipal Jwt jwt) {
    return new Unread(inbox.unread(id(jwt)));
  }

  @PostMapping("/{id}/read")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  @RequiresPermission(Permissions.PROFILE_OWN_UPDATE)
  public void read(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
    inbox.markRead(id(jwt), id);
  }

  @PostMapping("/read-all")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  @RequiresPermission(Permissions.PROFILE_OWN_UPDATE)
  public void readAll(@AuthenticationPrincipal Jwt jwt) {
    inbox.markAllRead(id(jwt));
  }

  private static UUID id(Jwt jwt) {
    return UUID.fromString(jwt.getSubject());
  }
}

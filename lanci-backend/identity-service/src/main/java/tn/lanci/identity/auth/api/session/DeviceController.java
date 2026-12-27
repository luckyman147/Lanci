package tn.lanci.identity.auth.api.session;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tn.lanci.platform.security.permission.Permissions;
import tn.lanci.platform.security.permission.RequiresPermission;

/**
 * Which front end this sign-in came from: the phone app, the website or the back office. It is the "app"
 * claim of the access token (the X-LANCI-App header given at sign-in, kept through every refresh), so any
 * service can read the same answer from the token without calling identity.
 */
@RestController
@RequestMapping("/api/v1/auth/session")
public class DeviceController {

  /** {@code app} is "web", "mobile" or "backoffice", or "unknown" for a token issued before this existed. */
  public record SessionInfo(String app, boolean mobile) {}

  @GetMapping
  @RequiresPermission(Permissions.PROFILE_OWN_READ)
  public SessionInfo session(@AuthenticationPrincipal Jwt jwt) {
    String app = jwt.getClaimAsString("app");
    return new SessionInfo(app == null ? "unknown" : app, "mobile".equals(app));
  }
}

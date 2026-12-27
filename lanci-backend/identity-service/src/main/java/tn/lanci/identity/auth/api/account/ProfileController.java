package tn.lanci.identity.auth.api.account;

import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tn.lanci.identity.auth.api.dto.AuthRequests.UpdateProfileRequest;
import tn.lanci.identity.auth.app.AuthFacade;
import tn.lanci.identity.auth.app.AuthModels.UpdateProfileCommand;
import tn.lanci.identity.auth.app.AuthModels.UserView;
import tn.lanci.platform.security.permission.Permissions;
import tn.lanci.platform.security.permission.RequiresPermission;

/** The signed-in user and their Profile. */
@RestController
@RequestMapping("/api/v1/auth/me")
public class ProfileController {

  private final AuthFacade auth;

  ProfileController(AuthFacade auth) {
    this.auth = auth;
  }

  @GetMapping
  @RequiresPermission(Permissions.PROFILE_OWN_READ)
  public UserView me(@AuthenticationPrincipal Jwt jwt) {
    return auth.me(UUID.fromString(jwt.getSubject()));
  }

  @PutMapping("/profile")
  @RequiresPermission(Permissions.PROFILE_OWN_UPDATE)
  public UserView updateProfile(@AuthenticationPrincipal Jwt jwt,
      @Valid @RequestBody UpdateProfileRequest r) {
    return auth.updateProfile(UUID.fromString(jwt.getSubject()),
        new UpdateProfileCommand(r.firstName(), r.lastName(), r.displayName(), r.locale()));
  }
}

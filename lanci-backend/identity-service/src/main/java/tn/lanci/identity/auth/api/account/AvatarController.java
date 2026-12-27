package tn.lanci.identity.auth.api.account;

import java.io.IOException;
import java.time.Duration;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import tn.lanci.identity.auth.app.AuthFacade;
import tn.lanci.identity.auth.app.AuthModels.UserView;
import tn.lanci.identity.auth.app.profile.AvatarUseCases;
import tn.lanci.platform.security.permission.Permissions;
import tn.lanci.platform.security.permission.PublicEndpoint;
import tn.lanci.platform.security.permission.RequiresPermission;

/** The picture of the signed-in person, and its public address (random, like an image of the portfolio). */
@RestController
@RequestMapping("/api/v1/auth")
public class AvatarController {

  private final AvatarUseCases avatars;
  private final AuthFacade auth;

  AvatarController(AvatarUseCases avatars, AuthFacade auth) {
    this.avatars = avatars;
    this.auth = auth;
  }

  @PutMapping(value = "/me/avatar", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  @RequiresPermission(Permissions.PROFILE_OWN_UPDATE)
  public UserView set(@AuthenticationPrincipal Jwt jwt, @RequestParam("file") MultipartFile file) throws IOException {
    UUID id = UUID.fromString(jwt.getSubject());
    avatars.set(id, file.getBytes());
    return auth.me(id);
  }

  @DeleteMapping("/me/avatar")
  @RequiresPermission(Permissions.PROFILE_OWN_UPDATE)
  public UserView remove(@AuthenticationPrincipal Jwt jwt) {
    UUID id = UUID.fromString(jwt.getSubject());
    avatars.remove(id);
    return auth.me(id);
  }

  /** Public like a CDN address: a browser cannot send a token in an image tag. The id is random and unlisted. */
  @GetMapping("/avatars/{id}")
  @PublicEndpoint
  public ResponseEntity<byte[]> serve(@PathVariable UUID id) {
    return avatars.serve(id)
        .map(a -> ResponseEntity.ok().contentType(MediaType.parseMediaType(a.contentType()))
            .cacheControl(CacheControl.maxAge(Duration.ofDays(30)).cachePublic().immutable())
            .header("X-Content-Type-Options", "nosniff").body(a.bytes()))
        .orElseGet(() -> ResponseEntity.notFound().build());
  }
}

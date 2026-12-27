package tn.lanci.identity.auth.api.account;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tn.lanci.identity.auth.app.preferences.AccountPreferences;
import tn.lanci.identity.auth.app.preferences.AccountPreferences.NotificationsView;
import tn.lanci.identity.auth.app.preferences.AccountPreferences.PrivacyView;
import tn.lanci.identity.auth.domain.preferences.NotificationCategory;
import tn.lanci.platform.security.permission.Permissions;
import tn.lanci.platform.security.permission.RequiresPermission;

/** The signed-in person's email preferences and privacy summary (settings screens). */
@RestController
@RequestMapping("/api/v1/auth/me")
public class PreferencesController {

  public record NotificationChange(@NotNull NotificationCategory category, boolean enabled) {}

  private final AccountPreferences preferences;

  PreferencesController(AccountPreferences preferences) {
    this.preferences = preferences;
  }

  @GetMapping("/notifications")
  @RequiresPermission(Permissions.PROFILE_OWN_READ)
  public NotificationsView notifications(@AuthenticationPrincipal Jwt jwt) {
    return preferences.notifications(id(jwt));
  }

  @PutMapping("/notifications")
  @RequiresPermission(Permissions.PROFILE_OWN_UPDATE)
  public NotificationsView setNotification(@AuthenticationPrincipal Jwt jwt,
      @Valid @RequestBody NotificationChange body) {
    return preferences.setNotification(id(jwt), body.category(), body.enabled());
  }

  @GetMapping("/privacy")
  @RequiresPermission(Permissions.PROFILE_OWN_READ)
  public PrivacyView privacy(@AuthenticationPrincipal Jwt jwt) {
    return preferences.privacy(id(jwt));
  }

  /** The account data as a JSON file. */
  @GetMapping("/export")
  @RequiresPermission(Permissions.PROFILE_OWN_READ)
  public ResponseEntity<Map<String, Object>> export(@AuthenticationPrincipal Jwt jwt) {
    return ResponseEntity.ok()
        .header(HttpHeaders.CONTENT_DISPOSITION,
            ContentDisposition.attachment().filename("lanci-account-data.json").build().toString())
        .contentType(MediaType.APPLICATION_JSON)
        .body(preferences.export(id(jwt)));
  }

  private static UUID id(Jwt jwt) {
    return UUID.fromString(jwt.getSubject());
  }
}

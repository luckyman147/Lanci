package tn.lanci.identity.admin.settings;

import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import tn.lanci.platform.security.permission.Permissions;
import tn.lanci.platform.security.permission.RequiresPermission;

/** Back office: edit the platform settings and the lists (permission catalog:manage). */
@RestController
@RequestMapping("/api/v1/admin")
public class SettingsControllers {

  record ValueRequest(Integer value) {}

  record ItemRequest(String value) {}

  record ItemPatch(String value, Boolean active) {}

  private final PlatformSettings settings;
  private final ManagedLists lists;

  SettingsControllers(PlatformSettings settings, ManagedLists lists) {
    this.settings = settings;
    this.lists = lists;
  }

  @GetMapping("/settings")
  @RequiresPermission(Permissions.CATALOG_MANAGE)
  public List<PlatformSettings.Setting> settings() {
    return settings.all();
  }

  @PutMapping("/settings/{key}")
  @RequiresPermission(Permissions.CATALOG_MANAGE)
  public PlatformSettings.Setting change(@AuthenticationPrincipal Jwt jwt, @PathVariable String key,
      @RequestBody ValueRequest r) {
    if (r.value() == null) {
      throw new tn.lanci.platform.error.ApiProblemException(422, "OUT_OF_RANGE", "A value is required", null);
    }
    return settings.set(UUID.fromString(jwt.getSubject()), key, r.value());
  }

  @GetMapping("/lists/{list}")
  @RequiresPermission(Permissions.CATALOG_MANAGE)
  public List<ManagedLists.Item> items(@PathVariable String list) {
    return lists.items(list, true);
  }

  @PostMapping("/lists/{list}")
  @ResponseStatus(HttpStatus.CREATED)
  @RequiresPermission(Permissions.CATALOG_MANAGE)
  public ManagedLists.Item add(@AuthenticationPrincipal Jwt jwt, @PathVariable String list,
      @RequestBody ItemRequest r) {
    return lists.add(UUID.fromString(jwt.getSubject()), list, r.value());
  }

  @PatchMapping("/lists/{list}/{id}")
  @RequiresPermission(Permissions.CATALOG_MANAGE)
  public ManagedLists.Item update(@AuthenticationPrincipal Jwt jwt, @PathVariable String list,
      @PathVariable UUID id, @RequestBody ItemPatch r) {
    return lists.update(UUID.fromString(jwt.getSubject()), list, id, r.value(), r.active());
  }
}

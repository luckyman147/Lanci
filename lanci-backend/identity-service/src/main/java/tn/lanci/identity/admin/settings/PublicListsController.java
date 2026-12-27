package tn.lanci.identity.admin.settings;

import java.util.List;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tn.lanci.platform.security.permission.PublicEndpoint;

/** What the verification form offers (schools, fields): active values only, the same for everyone. */
@RestController
@RequestMapping("/api/v1/lists")
public class PublicListsController {

  private final ManagedLists lists;

  PublicListsController(ManagedLists lists) {
    this.lists = lists;
  }

  @GetMapping("/{list}")
  @PublicEndpoint
  public ResponseEntity<List<String>> list(@PathVariable String list) {
    return ResponseEntity.ok().cacheControl(CacheControl.maxAge(java.time.Duration.ofMinutes(5)).cachePublic())
        .body(lists.active(list));
  }
}

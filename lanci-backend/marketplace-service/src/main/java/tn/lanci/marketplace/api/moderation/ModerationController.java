package tn.lanci.marketplace.api.moderation;

import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import tn.lanci.marketplace.app.moderation.ModerationRepository.Detail;
import tn.lanci.marketplace.app.moderation.ModerationRepository.QueuePage;
import tn.lanci.marketplace.app.moderation.ModerationRepository.Stats;
import tn.lanci.marketplace.app.moderation.ModerationService;
import tn.lanci.platform.security.permission.Permissions;
import tn.lanci.platform.security.permission.RequiresPermission;

/** Reporting an opportunity (any student or business) and the staff queue that handles the reports. */
@RestController
public class ModerationController {

  record ReportRequest(String reason, String details) {}

  record ReasonRequest(String reason) {}

  private final ModerationService moderation;

  ModerationController(ModerationService moderation) {
    this.moderation = moderation;
  }

  private static UUID me(Jwt jwt) {
    return UUID.fromString(jwt.getSubject());
  }

  @PostMapping("/api/v1/opportunities/{id}/report")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  @RequiresPermission(Permissions.REPORT_OWN_CREATE)
  public void report(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @RequestBody ReportRequest r) {
    moderation.report(me(jwt), id, r.reason(), r.details());
  }

  @GetMapping("/api/v1/admin/reports")
  @RequiresPermission(Permissions.OPPORTUNITY_MODERATE)
  public QueuePage queue(@RequestParam(defaultValue = "true") boolean open, @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "20") int size) {
    return moderation.queue(open, Math.max(page, 0), Math.min(Math.max(size, 1), 100));
  }

  @GetMapping("/api/v1/admin/reports/{opportunityId}")
  @RequiresPermission(Permissions.OPPORTUNITY_MODERATE)
  public Detail detail(@PathVariable UUID opportunityId) {
    return moderation.detail(opportunityId);
  }

  @PostMapping("/api/v1/admin/reports/{opportunityId}/dismiss")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  @RequiresPermission(Permissions.OPPORTUNITY_MODERATE)
  public void dismiss(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID opportunityId, @RequestBody ReasonRequest r) {
    moderation.dismiss(me(jwt), opportunityId, r.reason());
  }

  @PostMapping("/api/v1/admin/reports/{opportunityId}/hide")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  @RequiresPermission(Permissions.OPPORTUNITY_MODERATE)
  public void hide(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID opportunityId, @RequestBody ReasonRequest r) {
    moderation.hide(me(jwt), opportunityId, r.reason());
  }

  @PostMapping("/api/v1/admin/reports/{opportunityId}/remove")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  @RequiresPermission(Permissions.OPPORTUNITY_MODERATE)
  public void remove(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID opportunityId, @RequestBody ReasonRequest r) {
    moderation.remove(me(jwt), opportunityId, r.reason());
  }

  @PostMapping("/api/v1/admin/reports/{opportunityId}/restore")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  @RequiresPermission(Permissions.OPPORTUNITY_MODERATE)
  public void restore(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID opportunityId, @RequestBody ReasonRequest r) {
    moderation.restore(me(jwt), opportunityId, r.reason());
  }

  @GetMapping("/api/v1/admin/marketplace/stats")
  @RequiresPermission(Permissions.USER_READ)
  public Stats stats() {
    return moderation.stats();
  }
}

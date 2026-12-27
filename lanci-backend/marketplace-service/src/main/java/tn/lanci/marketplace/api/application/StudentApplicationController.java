package tn.lanci.marketplace.api.application;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import tn.lanci.marketplace.app.MarketModels.MyApplicationView;
import tn.lanci.marketplace.app.application.ApplicationsService;
import tn.lanci.marketplace.app.application.ApplyToOpportunity;
import tn.lanci.platform.security.permission.Permissions;
import tn.lanci.platform.security.permission.RequiresPermission;

/** P-01 and P-02: a student applies and follows their applications. */
@RestController
@RequestMapping("/api/v1")
public class StudentApplicationController {

  record ApplyRequest(String message, Integer offerPrice, Boolean attachCv) {}

  private final ApplyToOpportunity apply;
  private final ApplicationsService applications;

  StudentApplicationController(ApplyToOpportunity apply, ApplicationsService applications) {
    this.apply = apply;
    this.applications = applications;
  }

  @PostMapping("/opportunities/{id}/applications")
  @ResponseStatus(HttpStatus.CREATED)
  @RequiresPermission(Permissions.APPLICATION_OWN_CREATE)
  public Map<String, UUID> apply(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @RequestBody ApplyRequest r) {
    return Map.of("id", apply.execute(UUID.fromString(jwt.getSubject()), id, r.message(), r.offerPrice(),
        r.attachCv() == null || r.attachCv()));
  }

  @GetMapping("/applications/mine")
  @RequiresPermission(Permissions.APPLICATION_OWN_READ)
  public List<MyApplicationView> mine(@AuthenticationPrincipal Jwt jwt) {
    return applications.ofStudent(UUID.fromString(jwt.getSubject()));
  }
}

package tn.lanci.marketplace.api.application;

import java.util.List;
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
import tn.lanci.marketplace.app.MarketModels.ApplicantView;
import tn.lanci.marketplace.app.application.ApplicationsService;
import tn.lanci.marketplace.domain.application.ApplicationStatus;
import tn.lanci.platform.security.permission.Permissions;
import tn.lanci.platform.security.permission.RequiresPermission;

/** P-03: the business reads its applicants and answers them. */
@RestController
@RequestMapping("/api/v1/business")
public class ApplicantController {

  record AnswerRequest(ApplicationStatus status) {}

  private final ApplicationsService applications;

  ApplicantController(ApplicationsService applications) {
    this.applications = applications;
  }

  @GetMapping("/opportunities/{id}/applications")
  @RequiresPermission(Permissions.APPLICATION_RECEIVED_READ)
  public List<ApplicantView> applicants(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
    return applications.applicants(UUID.fromString(jwt.getSubject()), id);
  }

  /** The CV the candidate attached. Only the owner of the opportunity gets it; it is never cached or listed. */
  @GetMapping("/applications/{id}/cv")
  @RequiresPermission(Permissions.APPLICATION_RECEIVED_READ)
  public org.springframework.http.ResponseEntity<byte[]> cv(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
    var cv = applications.cv(UUID.fromString(jwt.getSubject()), id);
    return org.springframework.http.ResponseEntity.ok()
        .contentType(org.springframework.http.MediaType.APPLICATION_PDF)
        .header("Content-Disposition", org.springframework.http.ContentDisposition.attachment()
            .filename(cv.fileName(), java.nio.charset.StandardCharsets.UTF_8).build().toString())
        .header("X-Content-Type-Options", "nosniff")
        .cacheControl(org.springframework.http.CacheControl.noStore())
        .body(cv.bytes());
  }

  @PostMapping("/applications/{id}/answer")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  @RequiresPermission(Permissions.APPLICATION_RECEIVED_DECIDE)
  public void answer(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @RequestBody AnswerRequest r) {
    applications.answer(UUID.fromString(jwt.getSubject()), id, r.status());
  }
}

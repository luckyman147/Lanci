package tn.lanci.identity.company;

import java.io.IOException;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import tn.lanci.identity.company.CompanyVerificationService.CaseView;
import tn.lanci.identity.company.CompanyVerificationService.OpenedFile;
import tn.lanci.identity.company.CompanyVerificationService.Queue;
import tn.lanci.identity.company.CompanyVerificationService.StatusView;
import tn.lanci.platform.security.permission.Permissions;
import tn.lanci.platform.security.permission.RequiresPermission;

/**
 * The verification of a business. The business side lives under /api/v1/verification/company/me (same gateway door
 * as the students'), the reviewers' side under /api/v1/admin/verification/companies.
 */
@RestController
public class CompanyVerificationController {

  record DetailsRequest(String legalName, String taxId, String registryNumber, String representativeName) {}

  record ConsentRequest(String version) {}

  record RejectRequest(String reason, String note) {}

  private static final String ME = "/api/v1/verification/company/me";
  private static final String REVIEW = "/api/v1/admin/verification/companies";

  private final CompanyVerificationService verification;

  CompanyVerificationController(CompanyVerificationService verification) {
    this.verification = verification;
  }

  // ---- the business ----

  @GetMapping(ME)
  @RequiresPermission(Permissions.BUSINESS_OWN_MANAGE)
  public StatusView status(@AuthenticationPrincipal Jwt jwt) {
    return verification.status(id(jwt));
  }

  @PutMapping(ME + "/details")
  @RequiresPermission(Permissions.BUSINESS_OWN_MANAGE)
  public StatusView details(@AuthenticationPrincipal Jwt jwt, @RequestBody DetailsRequest r) {
    return verification.saveDetails(id(jwt), r.legalName(), r.taxId(), r.registryNumber(), r.representativeName());
  }

  @PostMapping(ME + "/consent")
  @RequiresPermission(Permissions.BUSINESS_OWN_MANAGE)
  public StatusView consent(@AuthenticationPrincipal Jwt jwt, @RequestBody ConsentRequest r) {
    return verification.acceptConsent(id(jwt), r.version());
  }

  @PostMapping(value = ME + "/documents", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  @RequiresPermission(Permissions.BUSINESS_OWN_MANAGE)
  public StatusView upload(@AuthenticationPrincipal Jwt jwt, @RequestParam("kind") String kind,
      @RequestParam("file") MultipartFile file) throws IOException {
    return verification.upload(id(jwt), kind, file.getOriginalFilename(), file.getBytes());
  }

  @PostMapping(ME + "/submit")
  @RequiresPermission(Permissions.BUSINESS_OWN_MANAGE)
  public StatusView submit(@AuthenticationPrincipal Jwt jwt) {
    return verification.submit(id(jwt));
  }

  @PostMapping(ME + "/restart")
  @RequiresPermission(Permissions.BUSINESS_OWN_MANAGE)
  public StatusView restart(@AuthenticationPrincipal Jwt jwt) {
    return verification.restart(id(jwt));
  }

  // ---- the reviewers ----

  @GetMapping(REVIEW)
  @RequiresPermission(Permissions.VERIFICATION_CASE_READ)
  public Queue queue(@RequestParam(defaultValue = "PENDING") String tab) {
    return verification.queue("DECIDED_TODAY".equals(tab));
  }

  @GetMapping(REVIEW + "/{id}")
  @RequiresPermission(Permissions.VERIFICATION_CASE_READ)
  public CaseView detail(@PathVariable UUID id) {
    return verification.detail(id);
  }

  @GetMapping(REVIEW + "/{id}/documents/{kind}")
  @RequiresPermission(Permissions.IDENTITY_DOCUMENT_OPEN)
  public ResponseEntity<byte[]> open(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @PathVariable String kind) {
    OpenedFile file = verification.open(id, kind, id(jwt));
    return ResponseEntity.ok().contentType(MediaType.parseMediaType(file.contentType()))
        .header(HttpHeaders.CONTENT_DISPOSITION,
            ContentDisposition.inline().filename(file.fileName(), java.nio.charset.StandardCharsets.UTF_8).build().toString())
        .header("X-Content-Type-Options", "nosniff").cacheControl(CacheControl.noStore()).body(file.bytes());
  }

  @PostMapping(REVIEW + "/{id}/approve")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  @RequiresPermission(Permissions.VERIFICATION_DECIDE)
  public void approve(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
    verification.approve(id, id(jwt));
  }

  @PostMapping(REVIEW + "/{id}/reject")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  @RequiresPermission(Permissions.VERIFICATION_DECIDE)
  public void reject(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @RequestBody RejectRequest r) {
    verification.reject(id, id(jwt), r.reason(), r.note());
  }

  private static UUID id(Jwt jwt) {
    return UUID.fromString(jwt.getSubject());
  }
}

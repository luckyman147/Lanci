package tn.lanci.identity.verification.api.student;

import java.io.IOException;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import tn.lanci.identity.verification.api.student.StudentRequests.ConsentRequest;
import tn.lanci.identity.verification.api.student.StudentRequests.DetailsRequest;
import tn.lanci.identity.verification.app.VerificationFacade;
import tn.lanci.identity.verification.app.VerificationModels.StatusView;
import tn.lanci.identity.verification.domain.document.DocumentKind;
import tn.lanci.platform.security.permission.Permissions;
import tn.lanci.platform.security.permission.RequiresPermission;

/** The student's own verification: details (W04), documents (W05) and status (W06). */
@RestController
@RequestMapping("/api/v1/verification/me")
public class StudentVerificationController {

  private final VerificationFacade verification;

  StudentVerificationController(VerificationFacade verification) {
    this.verification = verification;
  }

  @GetMapping
  @RequiresPermission(Permissions.VERIFICATION_OWN_SUBMIT)
  public StatusView status(@AuthenticationPrincipal Jwt jwt) {
    return verification.status(id(jwt));
  }

  @PutMapping("/details")
  @RequiresPermission(Permissions.VERIFICATION_OWN_SUBMIT)
  public StatusView saveDetails(@AuthenticationPrincipal Jwt jwt, @RequestBody DetailsRequest body) {
    return verification.saveDetails(id(jwt), body.toCommand());
  }

  @PostMapping("/consent")
  @RequiresPermission(Permissions.VERIFICATION_OWN_SUBMIT)
  public StatusView consent(@AuthenticationPrincipal Jwt jwt, @RequestBody ConsentRequest body) {
    return verification.acceptConsent(id(jwt), body.version());
  }

  @PostMapping("/documents")
  @RequiresPermission(Permissions.VERIFICATION_OWN_SUBMIT)
  public StatusView upload(@AuthenticationPrincipal Jwt jwt, @RequestParam DocumentKind kind,
      @RequestParam MultipartFile file) throws IOException {
    return verification.upload(id(jwt), kind, file.getOriginalFilename(), file.getBytes());
  }

  @PostMapping("/submit")
  @ResponseStatus(HttpStatus.ACCEPTED)
  @RequiresPermission(Permissions.VERIFICATION_OWN_SUBMIT)
  public StatusView submit(@AuthenticationPrincipal Jwt jwt) {
    return verification.submit(id(jwt));
  }

  @PostMapping("/restart")
  @RequiresPermission(Permissions.VERIFICATION_OWN_SUBMIT)
  public StatusView restart(@AuthenticationPrincipal Jwt jwt) {
    return verification.restart(id(jwt));
  }

  private static UUID id(Jwt jwt) {
    return UUID.fromString(jwt.getSubject());
  }
}

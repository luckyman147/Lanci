package tn.lanci.identity.verification.api.review;

import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import tn.lanci.identity.verification.api.review.ReviewRequests.EscalateRequest;
import tn.lanci.identity.verification.api.review.ReviewRequests.RejectRequest;
import tn.lanci.identity.verification.app.VerificationFacade;
import tn.lanci.identity.verification.app.VerificationModels.CaseView;
import tn.lanci.identity.verification.app.VerificationModels.OpenedDocument;
import tn.lanci.identity.verification.app.port.VerificationPorts.QueueTab;
import tn.lanci.identity.verification.app.review.queue.ReviewQueue;
import tn.lanci.identity.verification.domain.document.DocumentKind;
import tn.lanci.platform.security.permission.Permissions;
import tn.lanci.platform.security.permission.RequiresPermission;

/**
 * The reviewers' side (O03, O04). Reading the queue needs {@code verification:case:read}; opening a
 * document needs {@code identity:document:open}, which only the REVIEWER role holds.
 */
@RestController
@RequestMapping("/api/v1/admin/verification/cases")
public class ReviewController {

  private final VerificationFacade verification;

  ReviewController(VerificationFacade verification) {
    this.verification = verification;
  }

  @GetMapping
  @RequiresPermission(Permissions.VERIFICATION_CASE_READ)
  public ReviewQueue.Page queue(@RequestParam(defaultValue = "PENDING") QueueTab tab,
      @RequestParam(required = false) String q) {
    return verification.queue(tab, q);
  }

  @GetMapping("/{id}")
  @RequiresPermission(Permissions.VERIFICATION_CASE_READ)
  public CaseView detail(@PathVariable UUID id, Authentication auth) {
    return verification.caseDetail(id, mayReadCin(auth));
  }

  @PostMapping("/{id}/claim")
  @RequiresPermission(Permissions.IDENTITY_DOCUMENT_OPEN)
  public CaseView claim(@PathVariable UUID id, @AuthenticationPrincipal Jwt jwt, Authentication auth) {
    return verification.claim(id, UUID.fromString(jwt.getSubject()), mayReadCin(auth));
  }

  @GetMapping("/{id}/documents/{kind}")
  @RequiresPermission(Permissions.IDENTITY_DOCUMENT_OPEN)
  public ResponseEntity<byte[]> document(@PathVariable UUID id, @PathVariable DocumentKind kind,
      @AuthenticationPrincipal Jwt jwt) {
    OpenedDocument doc = verification.openDocument(id, kind, UUID.fromString(jwt.getSubject()));
    return ResponseEntity.ok()
        .contentType(MediaType.parseMediaType(doc.contentType()))
        .cacheControl(CacheControl.noStore())
        .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.inline().filename("document").build().toString())
        .header("X-Content-Type-Options", "nosniff")
        .body(doc.bytes());
  }

  @PostMapping("/{id}/approve")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  @RequiresPermission(Permissions.VERIFICATION_DECIDE)
  public void approve(@PathVariable UUID id, @AuthenticationPrincipal Jwt jwt) {
    verification.approve(id, UUID.fromString(jwt.getSubject()));
  }

  @PostMapping("/{id}/reject")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  @RequiresPermission(Permissions.VERIFICATION_DECIDE)
  public void reject(@PathVariable UUID id, @AuthenticationPrincipal Jwt jwt, @RequestBody RejectRequest body) {
    verification.reject(id, UUID.fromString(jwt.getSubject()), body.reason(), body.note());
  }

  @PostMapping("/{id}/escalate")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  @RequiresPermission(Permissions.VERIFICATION_DECIDE)
  public void escalate(@PathVariable UUID id, @AuthenticationPrincipal Jwt jwt,
      @RequestBody(required = false) EscalateRequest body) {
    verification.escalate(id, UUID.fromString(jwt.getSubject()), body == null ? null : body.note());
  }

  /** Whoever may open documents may read the full CIN number; everyone else sees its last digits. */
  private static boolean mayReadCin(Authentication auth) {
    return auth.getAuthorities().stream()
        .anyMatch(a -> a.getAuthority().equals(Permissions.IDENTITY_DOCUMENT_OPEN));
  }
}

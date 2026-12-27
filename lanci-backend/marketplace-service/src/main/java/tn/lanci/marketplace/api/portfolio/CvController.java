package tn.lanci.marketplace.api.portfolio;

import java.time.Instant;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import tn.lanci.marketplace.app.portfolio.CvService;
import tn.lanci.platform.security.permission.Permissions;
import tn.lanci.platform.security.permission.RequiresPermission;

/** The CV (PDF) a student keeps on their profile and attaches to applications. */
@RestController
@RequestMapping("/api/v1/portfolio/cv")
public class CvController {

  /** What the student sees about their CV; the file itself is never returned to them or to anyone by address. */
  record CvView(boolean present, String fileName, Integer sizeBytes, Instant uploadedAt) {}

  private final CvService cvs;

  CvController(CvService cvs) {
    this.cvs = cvs;
  }

  @GetMapping
  @RequiresPermission(Permissions.PORTFOLIO_OWN_MANAGE)
  public CvView mine(@AuthenticationPrincipal Jwt jwt) {
    return cvs.mine(me(jwt)).map(cv -> new CvView(true, cv.fileName(), cv.sizeBytes(), cv.uploadedAt()))
        .orElse(new CvView(false, null, null, null));
  }

  /** The student reads their own CV back (a preview in the page). Never cached, never shown by an address to others. */
  @GetMapping("/file")
  @RequiresPermission(Permissions.PORTFOLIO_OWN_MANAGE)
  public org.springframework.http.ResponseEntity<byte[]> file(@AuthenticationPrincipal Jwt jwt) {
    return cvs.file(me(jwt))
        .map(f -> org.springframework.http.ResponseEntity.ok()
            .contentType(MediaType.APPLICATION_PDF)
            .header("Content-Disposition", org.springframework.http.ContentDisposition.inline()
                .filename(f.fileName(), java.nio.charset.StandardCharsets.UTF_8).build().toString())
            .header("X-Content-Type-Options", "nosniff")
            .cacheControl(org.springframework.http.CacheControl.noStore())
            .body(f.bytes()))
        .orElseGet(() -> org.springframework.http.ResponseEntity.notFound().build());
  }

  @PutMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  @RequiresPermission(Permissions.PORTFOLIO_OWN_MANAGE)
  public CvView upload(@AuthenticationPrincipal Jwt jwt, @RequestParam("file") MultipartFile file)
      throws java.io.IOException {
    var cv = cvs.upload(me(jwt), file.getOriginalFilename(), file.getBytes());
    return new CvView(true, cv.fileName(), cv.sizeBytes(), cv.uploadedAt());
  }

  @DeleteMapping
  @ResponseStatus(HttpStatus.NO_CONTENT)
  @RequiresPermission(Permissions.PORTFOLIO_OWN_MANAGE)
  public void remove(@AuthenticationPrincipal Jwt jwt) {
    cvs.remove(me(jwt));
  }

  private static UUID me(Jwt jwt) {
    return UUID.fromString(jwt.getSubject());
  }
}

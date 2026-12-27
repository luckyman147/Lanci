package tn.lanci.marketplace.api.portfolio;

import java.time.Duration;
import java.util.List;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tn.lanci.marketplace.app.portfolio.ImageService;
import tn.lanci.marketplace.app.portfolio.PortfolioModels.ProjectView;
import tn.lanci.marketplace.app.portfolio.PortfolioService;
import tn.lanci.platform.security.permission.Permissions;
import tn.lanci.platform.security.permission.PublicEndpoint;
import tn.lanci.platform.security.permission.RequiresPermission;

/** What others see of a portfolio: Visible projects only, to signed-in users; images by their random address. */
@RestController
@RequestMapping("/api/v1/portfolio")
public class PublicPortfolioController {

  private final PortfolioService portfolio;
  private final ImageService images;

  PublicPortfolioController(PortfolioService portfolio, ImageService images) {
    this.portfolio = portfolio;
    this.images = images;
  }

  @GetMapping("/students/{studentId}/projects")
  @RequiresPermission(Permissions.OPPORTUNITY_BROWSE)
  public List<ProjectView> ofStudent(@PathVariable UUID studentId) {
    return portfolio.publicOf(studentId);
  }

  /** Public like a CDN address: a browser cannot send a token in an image tag. The id is random and unlisted. */
  @GetMapping("/images/{id}")
  @PublicEndpoint
  public ResponseEntity<byte[]> image(@PathVariable UUID id) {
    return images.serve(id)
        .map(s -> ResponseEntity.ok().contentType(MediaType.parseMediaType(s.contentType()))
            .cacheControl(CacheControl.maxAge(Duration.ofDays(365)).cachePublic().immutable())
            .header("X-Content-Type-Options", "nosniff").body(s.bytes()))
        .orElseGet(() -> ResponseEntity.notFound().build());
  }
}

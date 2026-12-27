package tn.lanci.marketplace.api.portfolio;

import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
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
import tn.lanci.marketplace.app.portfolio.ImageService;
import tn.lanci.marketplace.app.portfolio.PortfolioModels;
import tn.lanci.marketplace.app.portfolio.PortfolioModels.Command;
import tn.lanci.marketplace.app.portfolio.PortfolioModels.ImageView;
import tn.lanci.marketplace.app.portfolio.PortfolioModels.ProjectView;
import tn.lanci.marketplace.app.portfolio.PortfolioService;
import tn.lanci.platform.security.permission.Permissions;
import tn.lanci.platform.security.permission.RequiresPermission;

/** PF-01, PF-02: the signed-in student's own projects. */
@RestController
@RequestMapping("/api/v1/portfolio/projects")
public class PortfolioController {

  record ProjectRequest(String title, String description, String link, List<String> tags, Boolean visible) {}

  record VisibilityRequest(boolean visible) {}

  record MediaRequest(String kind, String url) {}

  private final PortfolioService portfolio;
  private final ImageService images;

  PortfolioController(PortfolioService portfolio, ImageService images) {
    this.portfolio = portfolio;
    this.images = images;
  }

  private static UUID me(Jwt jwt) {
    return UUID.fromString(jwt.getSubject());
  }

  private static Command command(ProjectRequest r) {
    return new Command(r.title(), r.description(), r.link(), r.tags(), r.visible());
  }

  @GetMapping
  @RequiresPermission(Permissions.PORTFOLIO_OWN_MANAGE)
  public List<ProjectView> mine(@AuthenticationPrincipal Jwt jwt) {
    return portfolio.mine(me(jwt));
  }

  @PostMapping
  @ResponseStatus(HttpStatus.CREATED)
  @RequiresPermission(Permissions.PORTFOLIO_OWN_MANAGE)
  public ProjectView create(@AuthenticationPrincipal Jwt jwt, @RequestBody ProjectRequest r) {
    return portfolio.create(me(jwt), command(r));
  }

  @PutMapping("/{id}")
  @RequiresPermission(Permissions.PORTFOLIO_OWN_MANAGE)
  public ProjectView edit(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @RequestBody ProjectRequest r) {
    return portfolio.edit(me(jwt), id, command(r));
  }

  @PutMapping("/{id}/visibility")
  @RequiresPermission(Permissions.PORTFOLIO_OWN_MANAGE)
  public ProjectView visibility(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
      @RequestBody VisibilityRequest r) {
    return portfolio.setVisible(me(jwt), id, r.visible());
  }

  @DeleteMapping("/{id}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  @RequiresPermission(Permissions.PORTFOLIO_OWN_MANAGE)
  public void delete(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
    portfolio.delete(me(jwt), id);
  }

  @PostMapping(value = "/{id}/images", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  @ResponseStatus(HttpStatus.CREATED)
  @RequiresPermission(Permissions.PORTFOLIO_OWN_MANAGE)
  public ImageView addImage(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
      @RequestParam("file") MultipartFile file) throws java.io.IOException {
    return images.add(me(jwt), id, file.getBytes());
  }

  @PostMapping("/{id}/links")
  @ResponseStatus(HttpStatus.CREATED)
  @RequiresPermission(Permissions.PORTFOLIO_OWN_MANAGE)
  public PortfolioModels.MediaLinkView addLink(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
      @RequestBody MediaRequest r) {
    return portfolio.addMedia(me(jwt), id, r.kind(), r.url());
  }

  @DeleteMapping("/{id}/links/{linkId}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  @RequiresPermission(Permissions.PORTFOLIO_OWN_MANAGE)
  public void removeLink(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @PathVariable UUID linkId) {
    portfolio.removeMedia(me(jwt), id, linkId);
  }

  @DeleteMapping("/{id}/images/{imageId}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  @RequiresPermission(Permissions.PORTFOLIO_OWN_MANAGE)
  public void removeImage(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @PathVariable UUID imageId) {
    images.remove(me(jwt), id, imageId);
  }
}

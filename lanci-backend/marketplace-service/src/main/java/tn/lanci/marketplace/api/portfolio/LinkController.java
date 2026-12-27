package tn.lanci.marketplace.api.portfolio;

import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import tn.lanci.marketplace.app.portfolio.LinkService;
import tn.lanci.marketplace.app.portfolio.LinkService.LinkView;
import tn.lanci.marketplace.domain.portfolio.PortfolioLink;
import tn.lanci.platform.security.permission.Permissions;
import tn.lanci.platform.security.permission.RequiresPermission;

/** The links a student puts on their profile (portfolio site, videos, projects), and what others see of them. */
@RestController
@RequestMapping("/api/v1/portfolio")
public class LinkController {

  record LinkRequest(PortfolioLink.Kind kind, String label, String url) {}

  private final LinkService links;

  LinkController(LinkService links) {
    this.links = links;
  }

  @GetMapping("/links")
  @RequiresPermission(Permissions.PORTFOLIO_OWN_MANAGE)
  public List<LinkView> mine(@AuthenticationPrincipal Jwt jwt) {
    return links.of(UUID.fromString(jwt.getSubject()));
  }

  @PostMapping("/links")
  @ResponseStatus(HttpStatus.CREATED)
  @RequiresPermission(Permissions.PORTFOLIO_OWN_MANAGE)
  public LinkView add(@AuthenticationPrincipal Jwt jwt, @RequestBody LinkRequest r) {
    return links.add(UUID.fromString(jwt.getSubject()), r.kind(), r.label(), r.url());
  }

  @DeleteMapping("/links/{id}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  @RequiresPermission(Permissions.PORTFOLIO_OWN_MANAGE)
  public void remove(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
    links.remove(UUID.fromString(jwt.getSubject()), id);
  }

  @GetMapping("/students/{studentId}/links")
  @RequiresPermission(Permissions.OPPORTUNITY_BROWSE)
  public List<LinkView> ofStudent(@PathVariable UUID studentId) {
    return links.of(studentId);
  }
}

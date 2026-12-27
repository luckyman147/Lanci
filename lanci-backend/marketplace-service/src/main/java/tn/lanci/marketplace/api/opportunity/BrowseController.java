package tn.lanci.marketplace.api.opportunity;

import java.time.Duration;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.context.request.WebRequest;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import tn.lanci.marketplace.app.MarketModels.OpportunityView;
import tn.lanci.marketplace.app.MarketModels.Page;
import tn.lanci.marketplace.app.opportunity.BrowseOpportunities;
import tn.lanci.marketplace.domain.opportunity.OpportunityType;
import tn.lanci.marketplace.domain.opportunity.WorkMode;
import tn.lanci.platform.security.permission.Permissions;
import tn.lanci.platform.security.permission.PublicEndpoint;
import tn.lanci.platform.security.permission.RequiresPermission;

/** O-03, O-04, O-06. The list is public (the landing page shows it); the full page needs a sign-in. */
@RestController
@RequestMapping("/api/v1/opportunities")
public class BrowseController {

  private final BrowseOpportunities browse;

  BrowseController(BrowseOpportunities browse) {
    this.browse = browse;
  }

  @GetMapping
  @PublicEndpoint
  public ResponseEntity<Page<OpportunityView>> list(WebRequest request, @RequestParam(required = false) String q,
      @RequestParam(required = false) String city, @RequestParam(required = false) OpportunityType type,
      @RequestParam(required = false) WorkMode mode, @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "12") int size) {
    String etag = browse.etag();
    if (request.checkNotModified(etag)) {
      return null; // the copy the client holds is still current: 304, nothing is searched or sent
    }
    // A short freshness window, then the client (or the gateway) asks again with If-None-Match and, as long as
    // nothing changed, gets a cheap 304. A change shows up at the next such question, a few seconds at most.
    return ResponseEntity.ok().eTag(etag)
        .cacheControl(CacheControl.maxAge(Duration.ofSeconds(5)).cachePublic()
            .staleWhileRevalidate(Duration.ofSeconds(30)))
        .body(browse.search(q, city, type, mode, page, size));
  }

  @GetMapping("/{id}")
  @RequiresPermission(Permissions.OPPORTUNITY_BROWSE)
  public OpportunityView detail(@PathVariable UUID id, Authentication auth) {
    boolean student = auth.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("ROLE_STUDENT"));
    return browse.detail(id, student ? UUID.fromString(((Jwt) auth.getPrincipal()).getSubject()) : null);
  }
}

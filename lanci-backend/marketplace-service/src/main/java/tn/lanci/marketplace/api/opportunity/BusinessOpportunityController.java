package tn.lanci.marketplace.api.opportunity;

import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import tn.lanci.marketplace.app.MarketModels.OpportunityView;
import tn.lanci.marketplace.app.opportunity.BusinessOpportunities;
import tn.lanci.platform.security.permission.Permissions;
import tn.lanci.platform.security.permission.RequiresPermission;

/** O-01, O-02: a business manages its own opportunities. Every call is scoped to the caller's company. */
@RestController
@RequestMapping("/api/v1/business/opportunities")
public class BusinessOpportunityController {

  private final BusinessOpportunities opportunities;

  BusinessOpportunityController(BusinessOpportunities opportunities) {
    this.opportunities = opportunities;
  }

  @PostMapping
  @ResponseStatus(HttpStatus.CREATED)
  @RequiresPermission(Permissions.OPPORTUNITY_OWN_MANAGE)
  public OpportunityView post(@AuthenticationPrincipal Jwt jwt, @RequestBody OpportunityRequest r) {
    return opportunities.post(owner(jwt), r.toContent());
  }

  @GetMapping
  @RequiresPermission(Permissions.OPPORTUNITY_OWN_MANAGE)
  public List<OpportunityView> mine(@AuthenticationPrincipal Jwt jwt) {
    return opportunities.mine(owner(jwt));
  }

  @GetMapping("/{id}")
  @RequiresPermission(Permissions.OPPORTUNITY_OWN_MANAGE)
  public OpportunityView one(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
    return opportunities.one(owner(jwt), id);
  }

  @PutMapping("/{id}")
  @RequiresPermission(Permissions.OPPORTUNITY_OWN_MANAGE)
  public OpportunityView edit(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @RequestBody OpportunityRequest r) {
    return opportunities.edit(owner(jwt), id, r.toContent());
  }

  @PostMapping("/{id}/pause")
  @RequiresPermission(Permissions.OPPORTUNITY_OWN_MANAGE)
  public OpportunityView pause(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
    return opportunities.pause(owner(jwt), id);
  }

  @PostMapping("/{id}/resume")
  @RequiresPermission(Permissions.OPPORTUNITY_OWN_MANAGE)
  public OpportunityView resume(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
    return opportunities.resume(owner(jwt), id);
  }

  @PostMapping("/{id}/close")
  @RequiresPermission(Permissions.OPPORTUNITY_OWN_MANAGE)
  public OpportunityView close(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
    return opportunities.close(owner(jwt), id);
  }

  @DeleteMapping("/{id}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  @RequiresPermission(Permissions.OPPORTUNITY_OWN_MANAGE)
  public void delete(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
    opportunities.delete(owner(jwt), id);
  }

  private static UUID owner(Jwt jwt) {
    return UUID.fromString(jwt.getSubject());
  }
}

package tn.lanci.marketplace.api.company;

import java.util.UUID;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tn.lanci.marketplace.app.MarketModels.CompanyView;
import tn.lanci.marketplace.app.company.CompanyService;
import tn.lanci.marketplace.app.company.CompanyService.Command;
import tn.lanci.platform.security.permission.Permissions;
import tn.lanci.platform.security.permission.RequiresPermission;

/** B-01: the signed-in business's company page. */
@RestController
@RequestMapping("/api/v1/company/me")
public class CompanyController {

  record CompanyRequest(String name, String sector, String city, String description, String website) {}

  private final CompanyService companies;

  CompanyController(CompanyService companies) {
    this.companies = companies;
  }

  @GetMapping
  @RequiresPermission(Permissions.BUSINESS_OWN_MANAGE)
  public CompanyView get(@AuthenticationPrincipal Jwt jwt) {
    return companies.mine(UUID.fromString(jwt.getSubject()));
  }

  @PutMapping
  @RequiresPermission(Permissions.BUSINESS_OWN_MANAGE)
  public CompanyView save(@AuthenticationPrincipal Jwt jwt, @RequestBody CompanyRequest r) {
    return companies.save(UUID.fromString(jwt.getSubject()),
        new Command(r.name(), r.sector(), r.city(), r.description(), r.website()));
  }
}

package tn.lanci.marketplace.it.business;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;
import tn.lanci.marketplace.it.support.MarketTestBase;

/** A business that had a company page before the rule began keeps publishing during the grace period. */
@TestPropertySource(properties = {
    "lanci.marketplace.company-verification.required=true",
    "lanci.marketplace.company-verification.introduced-at=2099-01-01T00:00:00Z",
    "lanci.marketplace.company-verification.grace-days=30"})
class CompanyGraceIT extends MarketTestBase {

  @Test
  void aCompanyOlderThanTheRuleStillPublishesInsideTheGracePeriodButIsNotMarkedVerified() throws Exception {
    Person owner = business();
    call("PUT", "/api/v1/company/me", owner, company()).andExpect(status().isOk());

    // the rule "begins" in 2099, so this company (created now) is older than it and the grace has not ended
    call("POST", "/api/v1/business/opportunities", owner, opportunity("Grace work", "LOGO", "Tunis", 20))
        .andExpect(status().isCreated()).andExpect(jsonPath("$.companyVerified").value(false));
  }
}

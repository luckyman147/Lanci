package tn.lanci.marketplace.it.business;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.TestPropertySource;
import tn.lanci.marketplace.app.port.MarketPorts.CompanyStandingRepository;
import tn.lanci.marketplace.it.support.MarketTestBase;

/** Only a verified business publishes (here the rule began long ago, so nobody has a grace period left). */
@TestPropertySource(properties = {
    "lanci.marketplace.company-verification.required=true",
    "lanci.marketplace.company-verification.introduced-at=2020-01-01T00:00:00Z",
    "lanci.marketplace.company-verification.grace-days=30"})
class CompanyVerificationIT extends MarketTestBase {

  @Autowired CompanyStandingRepository standing;
  @Autowired org.springframework.jdbc.core.JdbcTemplate jdbc;

  private Map<String, Object> opportunity() {
    return opportunity("Verified work", "LOGO", "Tunis", 20);
  }

  @Test
  void anUnverifiedBusinessCannotPublishAndSaysWhy() throws Exception {
    Person owner = business();
    call("PUT", "/api/v1/company/me", owner, company()).andExpect(status().isOk())
        .andExpect(jsonPath("$.verified").value(false));

    // the rule began in 2020 and its grace is long over
    call("POST", "/api/v1/business/opportunities", owner, opportunity()).andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("COMPANY_NOT_VERIFIED"));
  }

  @Test
  void aVerifiedBusinessPublishesAndItsOpportunitiesAndPageCarryTheBadge() throws Exception {
    Person owner = business();
    call("PUT", "/api/v1/company/me", owner, company()).andExpect(status().isOk());
    standing.verify(owner.id(), Instant.now().plus(Duration.ofDays(300)), Instant.now());

    String id = json(call("POST", "/api/v1/business/opportunities", owner, opportunity()).andExpect(status().isCreated()))
        .get("id").asText();
    call("GET", "/api/v1/company/me", owner, null).andExpect(jsonPath("$.verified").value(true));
    call("GET", "/api/v1/opportunities/" + id, student(), null).andExpect(jsonPath("$.companyVerified").value(true));
    assertThat(json(call("GET", "/api/v1/opportunities?q=Verified", student(), null)).get("items").get(0)
        .get("companyVerified").asBoolean()).isTrue();
  }

  @Test
  void aVerificationThatRanOutStopsCounting() throws Exception {
    Person owner = business();
    call("PUT", "/api/v1/company/me", owner, company()).andExpect(status().isOk());
    standing.verify(owner.id(), Instant.now().minus(Duration.ofDays(1)), Instant.now());

    call("GET", "/api/v1/company/me", owner, null).andExpect(jsonPath("$.verified").value(false));
    call("POST", "/api/v1/business/opportunities", owner, opportunity()).andExpect(status().isForbidden());
  }

  @Test
  void aRejectionTakesTheStandingAway() throws Exception {
    Person owner = business();
    call("PUT", "/api/v1/company/me", owner, company()).andExpect(status().isOk());
    standing.verify(owner.id(), Instant.now().plus(Duration.ofDays(300)), Instant.now());
    standing.clear(owner.id());

    call("POST", "/api/v1/business/opportunities", owner, opportunity()).andExpect(status().isForbidden());
  }
}

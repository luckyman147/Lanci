package tn.lanci.marketplace.it.business;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;
import org.junit.jupiter.api.Test;
import tn.lanci.marketplace.it.support.MarketTestBase;

/** B-01: a business creates and edits its company page. */
class CompanyIT extends MarketTestBase {

  @Test
  void aBusinessWithoutACompanyPageGetsNotFound() throws Exception {
    call("GET", "/api/v1/company/me", business(), null).andExpect(status().isNotFound());
  }

  @Test
  void aBusinessCreatesThenEditsItsCompanyPage() throws Exception {
    Person owner = business();
    call("PUT", "/api/v1/company/me", owner, company()).andExpect(status().isOk())
        .andExpect(jsonPath("$.name").value("Café El Medina"));

    Map<String, Object> changed = Map.of("name", "Café El Medina 2", "sector", "Food", "city", "Sousse",
        "description", "New description for the café.", "website", "https://elmedina.tn");
    call("PUT", "/api/v1/company/me", owner, changed).andExpect(status().isOk());

    call("GET", "/api/v1/company/me", owner, null).andExpect(jsonPath("$.city").value("Sousse"))
        .andExpect(jsonPath("$.website").value("https://elmedina.tn"));
  }

  @Test
  void everyProblemIsReportedNextToItsField() throws Exception {
    Map<String, Object> bad = Map.of("name", " ", "sector", "Food", "city", "Tunis",
        "description", "x".repeat(2001), "website", "not a url");

    call("PUT", "/api/v1/company/me", business(), bad).andExpect(status().isUnprocessableEntity())
        .andExpect(jsonPath("$.errors[?(@.field=='name')].code").value("REQUIRED"))
        .andExpect(jsonPath("$.errors[?(@.field=='description')].code").value("TOO_LONG"))
        .andExpect(jsonPath("$.errors[?(@.field=='website')].code").value("WEBSITE_FORMAT"));
  }

  @Test
  void studentsAndAnonymousVisitorsCannotUseTheCompanyPage() throws Exception {
    call("GET", "/api/v1/company/me", student(), null).andExpect(status().isForbidden());
    call("PUT", "/api/v1/company/me", student(), company()).andExpect(status().isForbidden());
    call("GET", "/api/v1/company/me", null, null).andExpect(status().isUnauthorized());
  }

  @Test
  void aBusinessSeesOnlyItsOwnCompany() throws Exception {
    Person a = business();
    Person b = business();
    call("PUT", "/api/v1/company/me", a, company());
    call("GET", "/api/v1/company/me", b, null).andExpect(status().isNotFound());
  }
}

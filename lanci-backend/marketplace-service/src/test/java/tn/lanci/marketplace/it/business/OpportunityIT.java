package tn.lanci.marketplace.it.business;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;
import org.junit.jupiter.api.Test;
import tn.lanci.marketplace.it.support.MarketTestBase;

/** O-01, O-02: a business posts, edits, pauses, closes and deletes its own opportunities. */
class OpportunityIT extends MarketTestBase {

  private static final String BASE = "/api/v1/business/opportunities";

  @Test
  void posting_needsACompanyPageFirst() throws Exception {
    call("POST", BASE, business(), opportunity("Logo", "LOGO", "Tunis", 10)).andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("COMPANY_REQUIRED"));
  }

  @Test
  void aBusinessPostsAnOpportunityAndSeesItInItsList() throws Exception {
    Posted posted = postedBy("Logo for a café", "LOGO", "Tunis");

    call("GET", BASE, posted.owner(), null).andExpect(status().isOk())
        .andExpect(jsonPath("$[0].title").value("Logo for a café")).andExpect(jsonPath("$[0].status").value("ACTIVE"))
        .andExpect(jsonPath("$[0].applicants").value(0)).andExpect(jsonPath("$[0].companyName").value("Café El Medina"));
  }

  @Test
  void everyProblemOfTheFormIsReportedNextToItsField() throws Exception {
    Person owner = business();
    call("PUT", "/api/v1/company/me", owner, company());
    Map<String, Object> bad = opportunity(" ", "LOGO", "Tunis", -2);
    bad.put("budgetMin", 900);
    bad.put("budgetMax", 100);

    call("POST", BASE, owner, bad).andExpect(status().isUnprocessableEntity())
        .andExpect(jsonPath("$.errors[?(@.field=='title')].code").value("REQUIRED"))
        .andExpect(jsonPath("$.errors[?(@.field=='deadline')].code").value("DEADLINE_IN_PAST"))
        .andExpect(jsonPath("$.errors[?(@.field=='budgetMax')].code").value("BUDGET_RANGE"));
  }

  @Test
  void aBusinessEditsPausesResumesAndClosesItsOpportunity() throws Exception {
    Posted p = postedBy("Website", "WEB", "Sousse");
    String url = BASE + "/" + p.opportunityId();

    Map<String, Object> edited = opportunity("Website for a boutique", "WEB", "Sfax", 30);
    call("PUT", url, p.owner(), edited).andExpect(status().isOk()).andExpect(jsonPath("$.city").value("Sfax"));
    call("POST", url + "/pause", p.owner(), Map.of()).andExpect(jsonPath("$.status").value("PAUSED"));
    call("POST", url + "/pause", p.owner(), Map.of()).andExpect(status().isConflict());
    call("POST", url + "/resume", p.owner(), Map.of()).andExpect(jsonPath("$.status").value("ACTIVE"));
    call("POST", url + "/close", p.owner(), Map.of()).andExpect(jsonPath("$.status").value("CLOSED"));
    call("PUT", url, p.owner(), edited).andExpect(status().isConflict());
    call("POST", url + "/resume", p.owner(), Map.of()).andExpect(status().isConflict());
  }

  @Test
  void aDeletedOpportunityDisappearsEverywhere() throws Exception {
    Posted p = postedBy("Flyers", "PRINT", "Tunis");
    String url = BASE + "/" + p.opportunityId();

    call("DELETE", url, p.owner(), null).andExpect(status().isNoContent());

    call("GET", url, p.owner(), null).andExpect(status().isNotFound());
    call("GET", BASE, p.owner(), null).andExpect(jsonPath("$.length()").value(0));
    call("GET", "/api/v1/opportunities/" + p.opportunityId(), student(), null).andExpect(status().isNotFound());
  }

  @Test
  void aBusinessNeverReachesAnotherBusinessesOpportunity() throws Exception {
    Posted mine = postedBy("Mine", "LOGO", "Tunis");
    Person other = business();
    call("PUT", "/api/v1/company/me", other, company());
    String url = BASE + "/" + mine.opportunityId();

    call("GET", url, other, null).andExpect(status().isNotFound());
    call("PUT", url, other, opportunity("Hijacked", "LOGO", "Tunis", 5)).andExpect(status().isNotFound());
    call("POST", url + "/close", other, Map.of()).andExpect(status().isNotFound());
    call("DELETE", url, other, null).andExpect(status().isNotFound());
    call("GET", url, mine.owner(), null).andExpect(jsonPath("$.title").value("Mine"));
  }

  @Test
  void studentsCannotPostOrManage() throws Exception {
    Person s = student();
    call("POST", BASE, s, opportunity("Logo", "LOGO", "Tunis", 10)).andExpect(status().isForbidden());
    call("GET", BASE, s, null).andExpect(status().isForbidden());
    call("GET", BASE, null, null).andExpect(status().isUnauthorized());
  }
}

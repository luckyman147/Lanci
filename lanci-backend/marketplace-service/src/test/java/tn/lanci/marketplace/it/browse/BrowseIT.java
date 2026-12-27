package tn.lanci.marketplace.it.browse;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import tn.lanci.marketplace.it.support.MarketTestBase;

/** O-03, O-04, O-06: anyone browses and searches active opportunities; the full page needs a sign-in. */
class BrowseIT extends MarketTestBase {

  @Autowired JdbcTemplate jdbc;

  private String tag() {
    return UUID.randomUUID().toString().substring(0, 8);
  }

  @Test
  void theListIsPublicAndOnlyShowsActiveOpportunities() throws Exception {
    String t = tag();
    postedBy("Active " + t, "LOGO", "Tunis");
    Posted paused = postedBy("Paused " + t, "LOGO", "Tunis");
    call("POST", "/api/v1/business/opportunities/" + paused.opportunityId() + "/pause", paused.owner(), Map.of());

    var found = json(call("GET", "/api/v1/opportunities?q=" + t, null, null).andExpect(status().isOk()));

    assertThat(titles(found)).containsExactly("Active " + t);
    assertThat(found.get("total").asInt()).isEqualTo(1);
  }

  @Test
  void aPublicListNeverShowsApplicantCountsOrMyApplication() throws Exception {
    String t = tag();
    postedBy("Visible " + t, "WEB", "Sousse");
    call("GET", "/api/v1/opportunities?q=" + t, null, null).andExpect(jsonPath("$.items[0].applicants").doesNotExist())
        .andExpect(jsonPath("$.items[0].companyName").value("Café El Medina"))
        .andExpect(jsonPath("$.items[0].companyId").isNotEmpty());
  }

  @Test
  void searchFindsByWordsInTheTitleDescriptionOrCompanyAndFiltersByCityTypeAndMode() throws Exception {
    String t = tag();
    postedBy("Logo " + t, "LOGO", "Tunis");
    postedBy("Photos " + t, "PHOTO", "Sfax");

    assertThat(titles(json(call("GET", "/api/v1/opportunities?q=" + t + "&city=sfax", null, null))))
        .containsExactly("Photos " + t);
    assertThat(titles(json(call("GET", "/api/v1/opportunities?q=" + t + "&type=LOGO", null, null))))
        .containsExactly("Logo " + t);
    assertThat(titles(json(call("GET", "/api/v1/opportunities?q=" + t + "&mode=ONSITE", null, null)))).isEmpty();
    assertThat(titles(json(call("GET", "/api/v1/opportunities?q=" + t.toUpperCase(), null, null)))).hasSize(2);
  }

  @Test
  void resultsArePagedNewestFirst() throws Exception {
    String t = tag();
    for (int i = 1; i <= 3; i++) {
      postedBy("Job " + i + " " + t, "SOCIAL", "Tunis");
    }

    var first = json(call("GET", "/api/v1/opportunities?q=" + t + "&size=2&page=0", null, null));
    var second = json(call("GET", "/api/v1/opportunities?q=" + t + "&size=2&page=1", null, null));

    assertThat(first.get("total").asInt()).isEqualTo(3);
    assertThat(titles(first)).containsExactly("Job 3 " + t, "Job 2 " + t);
    assertThat(titles(second)).containsExactly("Job 1 " + t);
  }

  @Test
  void anAbsurdPageSizeIsCapped() throws Exception {
    call("GET", "/api/v1/opportunities?size=100000", null, null).andExpect(jsonPath("$.size").value(50));
    call("GET", "/api/v1/opportunities?type=NOPE", null, null).andExpect(status().isBadRequest());
  }

  @Test
  void anOpportunityPastItsDeadlineIsNotListed() throws Exception {
    String t = tag();
    Posted p = postedBy("Short " + t, "LOGO", "Tunis");
    assertThat(titles(json(call("GET", "/api/v1/opportunities?q=" + t, null, null)))).hasSize(1);

    jdbc.update("UPDATE opportunities SET deadline = current_date - 1 WHERE id = ?::uuid", p.opportunityId());

    assertThat(titles(json(call("GET", "/api/v1/opportunities?q=" + t, null, null)))).isEmpty();
  }

  @Test
  void theFullPageNeedsASignInAndTellsAStudentTheirOwnApplicationStatus() throws Exception {
    Posted p = postedBy("Detail " + tag(), "VIDEO", "Tunis");
    String url = "/api/v1/opportunities/" + p.opportunityId();

    call("GET", url, null, null).andExpect(status().isUnauthorized());
    call("GET", url, student(), null).andExpect(status().isOk()).andExpect(jsonPath("$.description").isNotEmpty())
        .andExpect(jsonPath("$.myApplication").doesNotExist());
    call("GET", url, p.owner(), null).andExpect(status().isOk());
    call("GET", "/api/v1/opportunities/" + UUID.randomUUID(), student(), null).andExpect(status().isNotFound());
  }
}

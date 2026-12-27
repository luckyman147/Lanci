package tn.lanci.marketplace.it.browse;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import tn.lanci.marketplace.it.support.MarketTestBase;

/** The public list is cached under a version: a change is visible at once, and "nothing changed" costs a 304. */
class CacheVersionIT extends MarketTestBase {

  @Autowired JdbcTemplate jdbc;

  private static final String LIST = "/api/v1/opportunities?size=50";

  private MvcResult get(String url, String etag) throws Exception {
    var request = MockMvcRequestBuilders.get(url);
    if (etag != null) {
      request.header("If-None-Match", etag);
    }
    return mvc.perform(request).andReturn();
  }

  private List<String> titlesOf(MvcResult result) throws Exception {
    return titles(mapper.readTree(result.getResponse().getContentAsString()));
  }

  @Test
  void theListCarriesAnEtagAndAFreshnessWindow() throws Exception {
    MvcResult first = mvc.perform(MockMvcRequestBuilders.get(LIST)).andExpect(status().isOk())
        .andExpect(header().string("ETag", containsString("opportunities-v")))
        .andExpect(header().string("Cache-Control", containsString("max-age=5")))
        .andExpect(header().string("Cache-Control", containsString("public"))).andReturn();
    assertThat(first.getResponse().getHeader("ETag")).startsWith("W/");
  }

  @Test
  void nothingChangedMeansA304WithNoBody() throws Exception {
    String etag = get(LIST, null).getResponse().getHeader("ETag");
    MvcResult again = get(LIST, etag);
    assertThat(again.getResponse().getStatus()).isEqualTo(304);
    assertThat(again.getResponse().getContentAsString()).isEmpty();
    assertThat(get(LIST, "W/\"some-old-version\"").getResponse().getStatus()).isEqualTo(200);
  }

  @Test
  void postingMakesTheNewOpportunityVisibleAtOnceAndChangesTheEtag() throws Exception {
    MvcResult before = get(LIST, null); // the answer is now cached
    String oldEtag = before.getResponse().getHeader("ETag");
    String title = "Versioned logo " + UUID.randomUUID().toString().substring(0, 8);
    postedBy(title, "LOGO", "Tunis");

    assertThat(get(LIST, oldEtag).getResponse().getStatus()).isEqualTo(200); // no longer a 304
    MvcResult after = get(LIST, null);
    assertThat(after.getResponse().getHeader("ETag")).isNotEqualTo(oldEtag);
    assertThat(titlesOf(after)).contains(title);
    assertThat(titlesOf(before)).doesNotContain(title);
  }

  @Test
  void pausingOrDeletingTakesItOffTheListAtOnce() throws Exception {
    String title = "Pausable " + UUID.randomUUID().toString().substring(0, 8);
    Posted posted = postedBy(title, "WEB", "Sfax");
    assertThat(titlesOf(get(LIST, null))).contains(title); // cached with it

    call("POST", "/api/v1/business/opportunities/" + posted.opportunityId() + "/pause", posted.owner(), null)
        .andExpect(status().isOk());
    assertThat(titlesOf(get(LIST, null))).doesNotContain(title);

    call("POST", "/api/v1/business/opportunities/" + posted.opportunityId() + "/resume", posted.owner(), null)
        .andExpect(status().isOk());
    assertThat(titlesOf(get(LIST, null))).contains(title);

    call("DELETE", "/api/v1/business/opportunities/" + posted.opportunityId(), posted.owner(), null)
        .andExpect(status().isNoContent());
    assertThat(titlesOf(get(LIST, null))).doesNotContain(title);
  }

  @Test
  void editingAnOpportunityOrItsCompanyShowsAtOnce() throws Exception {
    String title = "Editable " + UUID.randomUUID().toString().substring(0, 8);
    Posted posted = postedBy(title, "PHOTO", "Tunis");
    get(LIST, null); // cached

    Map<String, Object> edited = opportunity(title + " v2", "PHOTO", "Tunis", 20);
    call("PUT", "/api/v1/business/opportunities/" + posted.opportunityId(), posted.owner(), edited)
        .andExpect(status().isOk());
    assertThat(titlesOf(get(LIST, null))).contains(title + " v2").doesNotContain(title);

    Map<String, Object> renamed = new java.util.HashMap<>(company());
    renamed.put("name", "Renamed Company " + title.substring(title.length() - 8));
    call("PUT", "/api/v1/company/me", posted.owner(), renamed).andExpect(status().isOk());
    JsonNode page = mapper.readTree(get(LIST, null).getResponse().getContentAsString());
    assertThat(page.get("items").findValuesAsText("companyName")).contains((String) renamed.get("name"));
  }

  @Test
  void differentSearchesAreAnsweredCorrectlyEvenWhenCached() throws Exception {
    String word = "Uniqueword" + UUID.randomUUID().toString().substring(0, 6);
    postedBy("Poster " + word, "PRINT", "Bizerte");
    for (int i = 0; i < 2; i++) { // the second round is served from the cache
      assertThat(titlesOf(get("/api/v1/opportunities?q=" + word, null))).hasSize(1);
      assertThat(titlesOf(get("/api/v1/opportunities?q=" + word + "nothing", null))).isEmpty();
      assertThat(titlesOf(get("/api/v1/opportunities?q=" + word + "&city=Bizerte&type=PRINT", null))).hasSize(1);
      assertThat(titlesOf(get("/api/v1/opportunities?q=" + word + "&type=LOGO", null))).isEmpty();
    }
  }

  @Test
  void theDatabaseRaisesTheVersionForAnyChangeAndAnApplicationDoesNotCount() throws Exception {
    Posted posted = postedBy("Trigger " + UUID.randomUUID().toString().substring(0, 8), "LOGO", "Tunis");
    String etag = get(LIST, null).getResponse().getHeader("ETag");
    assertThat(get(LIST, etag).getResponse().getStatus()).isEqualTo(304);

    // someone applies: the public list shows nothing about applications, so the cached copy stays valid
    Person student = verifiedStudent();
    call("POST", "/api/v1/opportunities/" + posted.opportunityId() + "/applications", student,
        Map.of("message", "I would love to work on this project.")).andExpect(status().isCreated());
    assertThat(get(LIST, etag).getResponse().getStatus()).isEqualTo(304);

    // a change made outside the service (a manual fix) still invalidates it
    jdbc.update("UPDATE opportunities SET title = title || ' (fixed)' WHERE id = ?::uuid", posted.opportunityId());
    MvcResult changed = get(LIST, etag);
    assertThat(changed.getResponse().getStatus()).isEqualTo(200);
    assertThat(changed.getResponse().getHeader("ETag")).isNotEqualTo(etag);
    assertThat(titlesOf(changed)).anyMatch(title -> title.endsWith("(fixed)"));
  }
}

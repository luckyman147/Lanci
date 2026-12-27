package tn.lanci.marketplace.it.portfolio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.Map;
import org.junit.jupiter.api.Test;
import tn.lanci.marketplace.it.support.MarketTestBase;

/** Links on a student's profile: portfolio site, videos, projects. */
class ProfileLinksIT extends MarketTestBase {

  static final String L = "/api/v1/portfolio/links";

  static Map<String, Object> link(String kind, String label, String url) {
    return Map.of("kind", kind, "label", label, "url", url);
  }

  @Test
  void aStudentAddsAndRemovesLinksAndOthersSeeThem() throws Exception {
    Person me = student();
    JsonNode site = json(call("POST", L, me, link("PORTFOLIO", "My site", "https://amine.design"))
        .andExpect(status().isCreated()).andExpect(jsonPath("$.kind").value("PORTFOLIO")));
    call("POST", L, me, link("VIDEO", "Showreel", "https://youtu.be/abc123")).andExpect(status().isCreated());

    assertThat(json(call("GET", L, me, null)).findValuesAsText("url"))
        .containsExactly("https://amine.design", "https://youtu.be/abc123");
    call("GET", "/api/v1/portfolio/students/" + me.id() + "/links", business(), null)
        .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(2));

    call("DELETE", L + "/" + site.get("id").asText(), me, null).andExpect(status().isNoContent());
    call("DELETE", L + "/" + site.get("id").asText(), me, null).andExpect(status().isNotFound());
    assertThat(json(call("GET", L, me, null))).hasSize(1);
  }

  @Test
  void onlyWebAddressesAreAccepted() throws Exception {
    Person me = student();
    for (String bad : new String[] {"javascript:alert(1)", "ftp://x.tn/a", "amine.design", "https://a b.tn", "", "https://x.tn/\"onmouseover=1"}) {
      call("POST", L, me, link("OTHER", "x", bad)).andExpect(status().isUnprocessableEntity())
          .andExpect(jsonPath("$.errors[?(@.field=='url')].code").value("LINK_FORMAT"));
    }
    assertThat(json(call("GET", L, me, null))).isEmpty();
  }

  @Test
  void aLinkCannotBeAddedTwiceAndAProfileHoldsTenAtMost() throws Exception {
    Person me = student();
    call("POST", L, me, link("PROJECT", "One", "https://example.tn/0")).andExpect(status().isCreated());
    call("POST", L, me, link("PROJECT", "Again", "https://example.tn/0")).andExpect(status().isUnprocessableEntity())
        .andExpect(jsonPath("$.errors[?(@.field=='url')].code").value("DUPLICATE"));
    for (int i = 1; i < 10; i++) {
      call("POST", L, me, link("PROJECT", "P" + i, "https://example.tn/" + i)).andExpect(status().isCreated());
    }
    call("POST", L, me, link("PROJECT", "Eleven", "https://example.tn/11")).andExpect(status().is4xxClientError());
    assertThat(json(call("GET", L, me, null))).hasSize(10);
  }

  @Test
  void aStudentCannotRemoveAnotherStudentsLink() throws Exception {
    Person owner = student();
    Person other = student();
    String id = json(call("POST", L, owner, link("OTHER", "Mine", "https://owner.tn"))).get("id").asText();

    call("DELETE", L + "/" + id, other, null).andExpect(status().isNotFound());
    assertThat(json(call("GET", L, owner, null))).hasSize(1);
  }

  @Test
  void aBusinessHasNoLinksOfItsOwn() throws Exception {
    call("POST", L, business(), link("OTHER", "x", "https://biz.tn")).andExpect(status().isForbidden());
  }
}

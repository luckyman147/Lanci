package tn.lanci.marketplace.it.portfolio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import tn.lanci.marketplace.it.support.MarketTestBase;

/** Extra links and videos on a project. */
class ProjectLinksIT extends MarketTestBase {

  static final String P = "/api/v1/portfolio/projects";

  private String project(Person me) throws Exception {
    return json(call("POST", P, me, Map.of("title", "Cafe brand", "description", "Logo and menu.",
        "tags", List.of("logo")))).get("id").asText();
  }

  @Test
  void aStudentAddsALinkAndAVideoAndOthersSeeThemOnTheVisibleProject() throws Exception {
    Person me = student();
    String id = project(me);

    call("POST", P + "/" + id + "/links", me, Map.of("kind", "VIDEO", "url", "https://youtu.be/abc"))
        .andExpect(status().isCreated()).andExpect(jsonPath("$.kind").value("VIDEO"));
    JsonNode link = json(call("POST", P + "/" + id + "/links", me, Map.of("kind", "LINK", "url", "https://behance.net/x")));

    JsonNode mine = json(call("GET", P, me, null));
    assertThat(mine.get(0).get("links")).hasSize(2);
    assertThat(mine.get(0).get("links").get(0).get("kind").asText()).isEqualTo("VIDEO");
    JsonNode seen = json(call("GET", "/api/v1/portfolio/students/" + me.id() + "/projects", business(), null));
    assertThat(seen.get(0).get("links")).hasSize(2);

    call("DELETE", P + "/" + id + "/links/" + link.get("id").asText(), me, null).andExpect(status().isNoContent());
    call("DELETE", P + "/" + id + "/links/" + link.get("id").asText(), me, null).andExpect(status().isNotFound());
    assertThat(json(call("GET", P, me, null)).get(0).get("links")).hasSize(1);
  }

  @Test
  void onlyWebAddressesAndKnownKindsAreAccepted() throws Exception {
    Person me = student();
    String id = project(me);
    for (String bad : new String[] {"javascript:alert(1)", "ftp://x.tn", "youtu.be/abc", ""}) {
      call("POST", P + "/" + id + "/links", me, Map.of("kind", "VIDEO", "url", bad))
          .andExpect(status().isUnprocessableEntity())
          .andExpect(jsonPath("$.errors[?(@.field=='url')].code").value("LINK_FORMAT"));
    }
    call("POST", P + "/" + id + "/links", me, Map.of("kind", "FILE", "url", "https://x.tn/a"))
        .andExpect(status().isUnprocessableEntity());
  }

  @Test
  void duplicatesAndMoreThanFiveAreRefused() throws Exception {
    Person me = student();
    String id = project(me);
    call("POST", P + "/" + id + "/links", me, Map.of("kind", "LINK", "url", "https://x.tn/0")).andExpect(status().isCreated());
    call("POST", P + "/" + id + "/links", me, Map.of("kind", "LINK", "url", "https://x.tn/0"))
        .andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.errors[?(@.field=='url')].code").value("DUPLICATE"));
    for (int i = 1; i < 5; i++) {
      call("POST", P + "/" + id + "/links", me, Map.of("kind", "LINK", "url", "https://x.tn/" + i)).andExpect(status().isCreated());
    }
    call("POST", P + "/" + id + "/links", me, Map.of("kind", "LINK", "url", "https://x.tn/6")).andExpect(status().is4xxClientError());
  }

  @Test
  void aStudentCannotTouchAnotherStudentsProject() throws Exception {
    Person owner = student();
    String id = project(owner);

    call("POST", P + "/" + id + "/links", student(), Map.of("kind", "LINK", "url", "https://x.tn/a"))
        .andExpect(status().isNotFound());
  }
}

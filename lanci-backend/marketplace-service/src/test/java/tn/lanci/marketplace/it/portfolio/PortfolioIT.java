package tn.lanci.marketplace.it.portfolio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import tn.lanci.marketplace.it.support.MarketTestBase;

/** PF-01, PF-02: a student's projects, who may see them, and who may change them. */
class PortfolioIT extends MarketTestBase {

  static final String P = "/api/v1/portfolio/projects";

  static Map<String, Object> project(String title) {
    return Map.of("title", title, "description", "What I made and how.", "link", "https://behance.net/me",
        "tags", List.of("logo", "branding"));
  }

  @Test
  void aStudentAddsEditsAndDeletesAProject() throws Exception {
    Person me = student();
    JsonNode created = json(call("POST", P, me, project("Cafe brand")).andExpect(status().isCreated()));
    assertThat(created.get("visible").asBoolean()).isTrue();
    assertThat(created.get("tags")).hasSize(2);
    assertThat(created.get("images")).isEmpty();
    String id = created.get("id").asText();

    call("PUT", P + "/" + id, me, project("Cafe brand v2")).andExpect(status().isOk())
        .andExpect(jsonPath("$.title").value("Cafe brand v2")).andExpect(jsonPath("$.visible").value(true));
    assertThat(json(call("GET", P, me, null)).findValuesAsText("title")).containsExactly("Cafe brand v2");

    call("DELETE", P + "/" + id, me, null).andExpect(status().isNoContent());
    call("DELETE", P + "/" + id, me, null).andExpect(status().isNotFound());
    assertThat(json(call("GET", P, me, null))).isEmpty();
  }

  @Test
  void problemsAreShownNextToTheirField() throws Exception {
    Person me = student();
    call("POST", P, me, Map.of("title", "", "description", "ok", "link", "ftp://x", "tags", List.of("a,b")))
        .andExpect(status().isUnprocessableEntity())
        .andExpect(jsonPath("$.errors[?(@.field=='title')].code").value("REQUIRED"))
        .andExpect(jsonPath("$.errors[?(@.field=='link')].code").value("LINK_FORMAT"))
        .andExpect(jsonPath("$.errors[?(@.field=='tags')].code").value("TAG_FORMAT"));
  }

  @Test
  void hiddenProjectsAreNeverShownToOthers() throws Exception {
    Person me = student();
    Person viewer = business();
    String shown = json(call("POST", P, me, project("Shown"))).get("id").asText();
    String hidden = json(call("POST", P, me, project("Hidden"))).get("id").asText();
    call("PUT", P + "/" + hidden + "/visibility", me, Map.of("visible", false)).andExpect(status().isOk())
        .andExpect(jsonPath("$.visible").value(false));

    String others = "/api/v1/portfolio/students/" + me.id() + "/projects";
    assertThat(json(call("GET", others, viewer, null)).findValuesAsText("id")).containsExactly(shown);
    assertThat(json(call("GET", P, me, null)).findValuesAsText("id")).containsExactlyInAnyOrder(shown, hidden);

    call("PUT", P + "/" + hidden + "/visibility", me, Map.of("visible", true)).andExpect(status().isOk());
    assertThat(json(call("GET", others, viewer, null))).hasSize(2);
    call("GET", others, null, null).andExpect(status().isUnauthorized());
  }

  @Test
  void aStudentCanNotTouchSomeoneElsesProject() throws Exception {
    Person owner = student();
    Person other = student();
    String id = json(call("POST", P, owner, project("Mine"))).get("id").asText();
    call("PUT", P + "/" + id, other, project("Stolen")).andExpect(status().isNotFound());
    call("PUT", P + "/" + id + "/visibility", other, Map.of("visible", false)).andExpect(status().isNotFound());
    call("DELETE", P + "/" + id, other, null).andExpect(status().isNotFound());
    assertThat(json(call("GET", P, owner, null)).get(0).get("title").asText()).isEqualTo("Mine");
  }

  @Test
  void onlyStudentsManageAPortfolio() throws Exception {
    Person owner = business();
    call("POST", P, owner, project("X")).andExpect(status().isForbidden());
    call("GET", P, owner, null).andExpect(status().isForbidden());
    call("POST", P, null, project("X")).andExpect(status().isUnauthorized());
  }

  @Test
  void aPortfolioHoldsUpToThirtyProjects() throws Exception {
    Person me = student();
    for (int i = 0; i < 30; i++) {
      call("POST", P, me, project("Project " + i)).andExpect(status().isCreated());
    }
    call("POST", P, me, project("One too many")).andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("WRONG_STATE"));
  }
}

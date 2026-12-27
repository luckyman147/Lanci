package tn.lanci.identity.auth.it.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import tn.lanci.identity.auth.domain.role.Role;
import tn.lanci.identity.auth.it.support.IntegrationTestBase;

/** Settings screens: which emails a person gets, what the account holds, and the data download. */
class PreferencesIT extends IntegrationTestBase {

  private static final String BASE = "/api/v1/auth/me";

  private ResultActions put(String path, String bearer, Object body) throws Exception {
    return mvc.perform(MockMvcRequestBuilders.put(path).contentType(MediaType.APPLICATION_JSON)
        .content(mapper.writeValueAsString(body)).header("X-LANCI-App", "web")
        .header(HttpHeaders.AUTHORIZATION, "Bearer " + bearer));
  }

  @Test
  void everyKindOfEmailIsOnUntilThePersonTurnsItOff() throws Exception {
    String token = sessions.accessToken(sessions.createUser(Role.STUDENT), "web");

    sessions.get(BASE + "/notifications", token)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.categories", hasSize(5)))
        .andExpect(jsonPath("$.categories[?(@.enabled == false)]").isEmpty());

    put(BASE + "/notifications", token, Map.of("category", "MESSAGES", "enabled", false))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.categories[?(@.category == 'MESSAGES')].enabled").value(contains(false)))
        .andExpect(jsonPath("$.categories[?(@.category == 'JOBS')].enabled").value(contains(true)));
    put(BASE + "/notifications", token, Map.of("category", "MESSAGES", "enabled", true))
        .andExpect(jsonPath("$.categories[?(@.enabled == false)]").isEmpty());
  }

  @Test
  void anUnknownKindIsRefusedAndSecurityEmailsCannotBeTurnedOff() throws Exception {
    String token = sessions.accessToken(sessions.createUser(Role.STUDENT), "web");

    put(BASE + "/notifications", token, Map.of("category", "PASSWORD_RESET", "enabled", false))
        .andExpect(status().is4xxClientError());
  }

  @Test
  void preferencesNeedASession() throws Exception {
    sessions.get(BASE + "/notifications", null).andExpect(status().isUnauthorized());
  }

  @Test
  void theMailSenderLearnsWhatWasTurnedOffThroughTheInternalContactEndpoint() throws Exception {
    String email = sessions.createUser(Role.BUSINESS);
    String token = sessions.accessToken(email, "web");
    UUID id = UUID.fromString(sessions.json(sessions.get(BASE, token)).get("id").asText());
    put(BASE + "/notifications", token, Map.of("category", "JOBS", "enabled", false)).andExpect(status().isOk());
    put(BASE + "/notifications", token, Map.of("category", "APPLICATIONS", "enabled", false)).andExpect(status().isOk());

    mvc.perform(MockMvcRequestBuilders.get("/api/v1/internal/users/" + id + "/contact")
            .header("X-Internal-Token", "test-internal-token"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.email").value(email))
        .andExpect(jsonPath("$.muted[0]").value("APPLICATIONS"))
        .andExpect(jsonPath("$.muted[1]").value("JOBS"))
        .andExpect(jsonPath("$.muted", hasSize(2)));
  }

  @Test
  void thePrivacyScreenShowsTheAcceptedTerms() throws Exception {
    String token = sessions.accessToken(sessions.createUser(Role.STUDENT), "web");

    sessions.get(BASE + "/privacy", token)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.termsVersion").value("test"))
        .andExpect(jsonPath("$.termsAcceptedAt").isNotEmpty())
        .andExpect(jsonPath("$.secondFactorEnabled").value(false));
  }

  @Test
  void theDataDownloadHoldsTheAccountButNeverASecret() throws Exception {
    String email = sessions.createUser(Role.STUDENT);
    String token = sessions.accessToken(email, "web");
    put(BASE + "/notifications", token, Map.of("category", "MESSAGES", "enabled", false));

    var result = sessions.get(BASE + "/export", token).andExpect(status().isOk()).andReturn().getResponse();
    assertThat(result.getHeader(HttpHeaders.CONTENT_DISPOSITION)).contains("lanci-account-data.json");
    JsonNode export = mapper.readTree(result.getContentAsString());

    assertThat(export.at("/account/email").asText()).isEqualTo(email);
    assertThat(export.at("/account/roles/0").asText()).isEqualTo("STUDENT");
    assertThat(export.at("/emailPreferences/MESSAGES").asBoolean()).isFalse();
    assertThat(export.at("/emailPreferences/JOBS").asBoolean()).isTrue();
    assertThat(result.getContentAsString()).doesNotContain("argon2").doesNotContain("passwordHash");
  }

  @Test
  void aStudentsAccountDataIsNeverAnotherPersonsData() throws Exception {
    String first = sessions.createUser(Role.STUDENT);
    String second = sessions.createUser(Role.STUDENT);
    String tokenFirst = sessions.accessToken(first, "web");
    put(BASE + "/notifications", tokenFirst, Map.of("category", "JOBS", "enabled", false));

    sessions.get(BASE + "/notifications", sessions.accessToken(second, "web"))
        .andExpect(jsonPath("$.categories[?(@.enabled == false)]").isEmpty());
  }
}

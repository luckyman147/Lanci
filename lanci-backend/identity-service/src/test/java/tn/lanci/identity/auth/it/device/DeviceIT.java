package tn.lanci.identity.auth.it.device;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.Base64;
import java.util.Map;
import org.junit.jupiter.api.Test;
import tn.lanci.identity.auth.domain.role.Role;
import tn.lanci.identity.auth.it.support.IntegrationTestBase;
import tn.lanci.identity.auth.it.support.Sessions;

/** "Did this user sign in from a phone?": the app claim of the token, and the endpoint that reads it. */
class DeviceIT extends IntegrationTestBase {

  private static final String SESSION = "/api/v1/auth/session";

  private String confirmedEmail() throws Exception {
    return sessions.createUser(Role.STUDENT);
  }

  private static String claim(String accessToken, String name) throws Exception {
    byte[] payload = Base64.getUrlDecoder().decode(accessToken.split("\\.")[1]);
    JsonNode json = new com.fasterxml.jackson.databind.ObjectMapper().readTree(payload);
    return json.path(name).asText(null);
  }

  @Test
  void aPhoneSignInIsMarkedMobileInTheTokenAndByTheEndpoint() throws Exception {
    String email = confirmedEmail();
    JsonNode login = sessions.json(sessions.login(email, Sessions.PASSWORD, "mobile", null));
    String token = login.get("accessToken").asText();
    assertThat(claim(token, "app")).isEqualTo("mobile");
    sessions.get(SESSION, token).andExpect(status().isOk()).andExpect(jsonPath("$.app").value("mobile"))
        .andExpect(jsonPath("$.mobile").value(true));
  }

  @Test
  void theWebsiteIsNotMobile() throws Exception {
    String token = sessions.json(sessions.login(confirmedEmail(), Sessions.PASSWORD, "web", null))
        .get("accessToken").asText();
    assertThat(claim(token, "app")).isEqualTo("web");
    sessions.get(SESSION, token).andExpect(status().isOk()).andExpect(jsonPath("$.app").value("web"))
        .andExpect(jsonPath("$.mobile").value(false));
  }

  @Test
  void theMarkSurvivesARefreshAndTheGraceAnswer() throws Exception {
    JsonNode login = sessions.json(sessions.login(confirmedEmail(), Sessions.PASSWORD, "mobile", null));
    String refresh = login.get("refreshToken").asText();

    JsonNode first = sessions.json(sessions.post("/api/v1/auth/refresh", "mobile", null, Map.of("refreshToken", refresh))
        .andExpect(status().isOk()));
    assertThat(claim(first.get("accessToken").asText(), "app")).isEqualTo("mobile");

    JsonNode again = sessions.json(sessions.post("/api/v1/auth/refresh", "mobile", null, Map.of("refreshToken", refresh))
        .andExpect(status().isOk())); // the same token again, inside the grace window
    assertThat(claim(again.get("accessToken").asText(), "app")).isEqualTo("mobile");
  }

  @Test
  void theEndpointNeedsASignIn() throws Exception {
    sessions.get(SESSION, null).andExpect(status().isUnauthorized());
  }
}

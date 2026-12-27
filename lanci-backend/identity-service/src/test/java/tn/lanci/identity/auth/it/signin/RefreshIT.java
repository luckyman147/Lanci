package tn.lanci.identity.auth.it.signin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static tn.lanci.identity.auth.it.support.Sessions.PASSWORD;

import java.time.Duration;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;
import tn.lanci.identity.auth.domain.role.Role;
import tn.lanci.identity.auth.it.support.IntegrationTestBase;

/** Story A-03: stay signed in (refresh rotation), and sign out. */
class RefreshIT extends IntegrationTestBase {

  private static final String REFRESH = "/api/v1/auth/refresh";

  private String signedInCookie() throws Exception {
    String email = sessions.createUser(Role.STUDENT);
    return sessions.refreshCookie(sessions.login(email, PASSWORD, "web", null));
  }

  @Test
  void refreshRotatesTheCookieAndTheOldOneStopsWorkingAfterTheGraceWindow() throws Exception {
    String first = signedInCookie();

    ResultActions rotated = sessions.postWithCookie(REFRESH, "web", first, Map.of())
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.accessToken").isNotEmpty());
    String second = sessions.refreshCookie(rotated);
    assertThat(second).isNotBlank().isNotEqualTo(first);

    clock.advance(Duration.ofSeconds(11));
    sessions.postWithCookie(REFRESH, "web", first, Map.of())
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("SESSION_INVALID"));
    // replay of an old token ended the whole session, including the newest cookie
    sessions.postWithCookie(REFRESH, "web", second, Map.of()).andExpect(status().isUnauthorized());
  }

  @Test
  void aParallelRefreshInsideTheGraceWindowDoesNotLogTheUserOut() throws Exception {
    String first = signedInCookie();
    String second = sessions.refreshCookie(sessions.postWithCookie(REFRESH, "web", first, Map.of()));

    sessions.postWithCookie(REFRESH, "web", first, Map.of())
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.accessToken").isNotEmpty())
        .andExpect(header().doesNotExist("Set-Cookie"));
    sessions.postWithCookie(REFRESH, "web", second, Map.of()).andExpect(status().isOk());
  }

  @Test
  void refreshNeedsACookieAndTheClientAppHeader() throws Exception {
    sessions.post(REFRESH, "web", null, Map.of()).andExpect(status().isUnauthorized());
    sessions.postWithCookie(REFRESH, null, signedInCookie(), Map.of())
        .andExpect(status().isUnprocessableEntity());
  }

  @Test
  void signingOutEndsTheSessionAndClearsTheCookie() throws Exception {
    String cookie = signedInCookie();

    ResultActions out = sessions.postWithCookie("/api/v1/auth/logout", "web", cookie, Map.of())
        .andExpect(status().isNoContent());
    assertThat(sessions.refreshCookie(out)).isEmpty();
    sessions.postWithCookie(REFRESH, "web", cookie, Map.of()).andExpect(status().isUnauthorized());
  }

  @Test
  void mobileRefreshesWithTheTokenInTheBody() throws Exception {
    String email = sessions.createUser(Role.STUDENT);
    String token = sessions.json(sessions.login(email, PASSWORD, "mobile", null)).get("refreshToken").asText();

    sessions.post(REFRESH, "mobile", null, Map.of("refreshToken", token))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.refreshToken").isNotEmpty())
        .andExpect(header().doesNotExist("Set-Cookie"));
  }

  @Test
  void aWebCookieCannotBeUsedFromAnotherClientApp() throws Exception {
    sessions.postWithCookie(REFRESH, "mobile", signedInCookie(), Map.of())
        .andExpect(status().isUnauthorized());
  }

  @Test
  void theWebSessionEndsAfterSevenDaysWithoutActivity() throws Exception {
    String cookie = signedInCookie();
    clock.advance(Duration.ofDays(7).plusSeconds(1));
    sessions.postWithCookie(REFRESH, "web", cookie, Map.of()).andExpect(status().isUnauthorized());
  }
}

package tn.lanci.identity.auth.it.signin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static tn.lanci.identity.auth.it.support.Sessions.PASSWORD;

import java.util.Map;
import org.junit.jupiter.api.Test;
import tn.lanci.identity.auth.domain.role.Role;
import tn.lanci.identity.auth.it.support.IntegrationTestBase;

/** Story A-03: signing in, and who may sign in where. */
class LoginIT extends IntegrationTestBase {

  @Test
  void webSignInReturnsAnAccessTokenAndAnHttpOnlyRefreshCookie() throws Exception {
    String email = sessions.createUser(Role.STUDENT);

    sessions.login(email, PASSWORD, "web", null)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.accessToken").isNotEmpty())
        .andExpect(jsonPath("$.refreshToken").doesNotExist())
        .andExpect(jsonPath("$.user.permissions").value(hasItem("profile:own:read")))
        .andExpect(header().string("Set-Cookie", containsString("lanci_rt=")))
        .andExpect(header().string("Set-Cookie", containsString("HttpOnly")))
        .andExpect(header().string("Set-Cookie", containsString("SameSite=Strict")))
        .andExpect(header().string("Set-Cookie", containsString("Path=/api/v1/auth")));
  }

  @Test
  void mobileGetsTheRefreshTokenInTheBodyAndStaysSignedInForThirtyDays() throws Exception {
    String email = sessions.createUser(Role.STUDENT);

    var response = sessions.login(email, PASSWORD, "mobile", null)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.refreshToken").isNotEmpty())
        .andExpect(header().doesNotExist("Set-Cookie"));

    assertThat(response).isNotNull();
    Long days = jdbc.queryForObject("SELECT extract(epoch FROM (r.expires_at - r.issued_at)) / 86400"
        + " FROM refresh_tokens r JOIN users u ON u.id = r.user_id WHERE u.email = ?", Long.class, email);
    assertThat(days).isEqualTo(30);
  }

  @Test
  void unknownEmailAndWrongPasswordLookTheSame() throws Exception {
    String email = sessions.createUser(Role.STUDENT);

    sessions.login(email, "wrong-password-1", "web", null)
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"))
        .andExpect(jsonPath("$.attemptsLeft").value(4));
    sessions.login("nobody@example.tn", "wrong-password-1", "web", null)
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"))
        .andExpect(jsonPath("$.attemptsLeft").doesNotExist());
  }

  @Test
  void teamAccountsCannotSignInOnAPhoneAndStudentsNotToTheBackOffice() throws Exception {
    String staff = sessions.createUser(Role.REVIEWER);
    String student = sessions.createUser(Role.STUDENT);

    sessions.login(staff, PASSWORD, "mobile", null)
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("USE_BACK_OFFICE"))
        .andExpect(jsonPath("$.accessToken").doesNotExist());
    sessions.login(student, PASSWORD, "backoffice", null)
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("FORBIDDEN"));
  }

  @Test
  void aSuspendedAccountCannotSignIn() throws Exception {
    String email = sessions.createUser(Role.BUSINESS);
    jdbc.update("UPDATE users SET status = 'SUSPENDED' WHERE email = ?", email);

    sessions.login(email, PASSWORD, "web", null)
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("ACCOUNT_SUSPENDED"));
  }

  @Test
  void theClientAppHeaderIsRequired() throws Exception {
    sessions.login("a@example.tn", PASSWORD, null, null)
        .andExpect(status().isUnprocessableEntity())
        .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
  }

  @Test
  void protectedEndpointsNeedAValidToken() throws Exception {
    String email = sessions.createUser(Role.STUDENT);
    String token = sessions.accessToken(email, "web");

    sessions.get("/api/v1/auth/me", null)
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
    sessions.get("/api/v1/auth/me", token + "x").andExpect(status().isUnauthorized());
    sessions.get("/api/v1/auth/me", token)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.email").value(email))
        .andExpect(jsonPath("$.profile.displayName").value("Test S."))
        .andExpect(jsonPath("$.roles").value(not(hasItem("ADMIN"))));
  }

  @Test
  void theProfileCanBeEditedByItsOwner() throws Exception {
    String email = sessions.createUser(Role.STUDENT);
    String token = sessions.accessToken(email, "web");

    mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put("/api/v1/auth/me/profile")
            .header("Authorization", "Bearer " + token).contentType("application/json")
            .content(mapper.writeValueAsString(Map.of("displayName", "Yosri", "locale", "ar"))))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.profile.displayName").value("Yosri"))
        .andExpect(jsonPath("$.profile.locale").value("ar"));
  }
}

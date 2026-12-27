package tn.lanci.identity.auth.it.password;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static tn.lanci.identity.auth.it.support.Sessions.PASSWORD;

import java.time.Duration;
import java.util.Map;
import org.junit.jupiter.api.Test;
import tn.lanci.identity.auth.domain.role.Role;
import tn.lanci.identity.auth.it.support.IntegrationTestBase;

/** Story A-04: the reset link works once, expires after an hour, and ends every session. */
class PasswordResetIT extends IntegrationTestBase {

  private static final String NEW_PASSWORD = "another-strong-pass-9";

  private String requestReset(String email) throws Exception {
    sessions.post("/api/v1/auth/forgot-password", null, null, Map.of("email", email))
        .andExpect(status().isAccepted());
    return sessions.outboxToken(email, "user.password-reset-requested");
  }

  private org.springframework.test.web.servlet.ResultActions reset(String token, String password) throws Exception {
    return sessions.post("/api/v1/auth/reset-password", null, null,
        Map.of("token", token, "newPassword", password));
  }

  @Test
  void theLinkWorksOnceChangesThePasswordAndEndsOldSessions() throws Exception {
    String email = sessions.createUser(Role.STUDENT);
    String oldSession = sessions.refreshCookie(sessions.login(email, PASSWORD, "web", null));
    String token = requestReset(email);

    reset(token, NEW_PASSWORD).andExpect(status().isNoContent());

    sessions.login(email, PASSWORD, "web", null).andExpect(status().isUnauthorized());
    sessions.login(email, NEW_PASSWORD, "web", null).andExpect(status().isOk());
    sessions.postWithCookie("/api/v1/auth/refresh", "web", oldSession, Map.of())
        .andExpect(status().isUnauthorized());
    reset(token, "yet-another-pass-77")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("TOKEN_INVALID"));
  }

  @Test
  void theLinkExpiresAfterOneHour() throws Exception {
    String email = sessions.createUser(Role.STUDENT);
    String token = requestReset(email);

    clock.advance(Duration.ofMinutes(61));

    reset(token, NEW_PASSWORD)
        .andExpect(status().isGone())
        .andExpect(jsonPath("$.code").value("TOKEN_EXPIRED"));
  }

  @Test
  void aWeakNewPasswordIsRefusedAndTheLinkStaysUsable() throws Exception {
    String email = sessions.createUser(Role.STUDENT);
    String token = requestReset(email);

    reset(token, "short").andExpect(status().isUnprocessableEntity());
    reset(token, NEW_PASSWORD).andExpect(status().isNoContent());
  }

  @Test
  void onlyTheNewestLinkWorks() throws Exception {
    String email = sessions.createUser(Role.STUDENT);
    String older = requestReset(email);
    clock.advance(Duration.ofSeconds(1)); // the test clock is frozen, so "newest" needs a later time
    String newer = requestReset(email);

    reset(older, NEW_PASSWORD).andExpect(status().isBadRequest());
    reset(newer, NEW_PASSWORD).andExpect(status().isNoContent());
  }

  @Test
  void resettingClearsALockout() throws Exception {
    String email = sessions.createUser(Role.STUDENT);
    for (int i = 0; i < 5; i++) {
      sessions.login(email, "wrong-password-" + i, "web", null);
    }
    sessions.login(email, PASSWORD, "web", null).andExpect(status().isLocked());

    reset(requestReset(email), NEW_PASSWORD).andExpect(status().isNoContent());

    sessions.login(email, NEW_PASSWORD, "web", null).andExpect(status().isOk());
  }

  @Test
  void anUnknownEmailGetsTheSameAnswerAndNoEmailIsQueued() throws Exception {
    sessions.post("/api/v1/auth/forgot-password", null, null, Map.of("email", "ghost@example.tn"))
        .andExpect(status().isAccepted());

    assertThat(jdbc.queryForObject("SELECT count(*) FROM outbox_events WHERE payload->'data'->>'email' = ?",
        Integer.class, "ghost@example.tn")).isZero();
  }
}
